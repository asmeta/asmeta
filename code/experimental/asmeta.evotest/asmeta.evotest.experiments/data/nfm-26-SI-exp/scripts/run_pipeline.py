#!/usr/bin/env python3
"""Run the NFM SI pipeline, or resume it: python3 run_pipeline.py (Linux, Python 3.9+).

No arguments. All output is in pipeline_run/ beside this script. See README.md.
The existing run.sh, parallel_analysis.py and random_check_removal.py do the work;
this file supplies isolation, memory admission, ordering and suite checkpoints.
"""

from concurrent.futures import ThreadPoolExecutor, as_completed
from contextlib import contextmanager
import csv
from datetime import datetime
import json
import math
import os
from pathlib import Path
import random
import re
import shutil
import signal
import subprocess
import sys
import tempfile
import threading
import time
import parallel_analysis as analysis
import random_check_removal as checks


HERE = Path(__file__).resolve().parent
DATA = HERE
ASM_EXAMPLES = HERE / "asm_examples"
ROOT = HERE / "pipeline_run"
ORIGINAL = ROOT / "scenarios"
ANALYZED = ROOT / "analyzed_scenarios"
BASE_APPROACHES = ("random", "evoavalla", "atgt")
VARIANTS = ("opt_", "check_opt_", "random_check_opt_", "all_check_opt_")
GIB = 1024 ** 3 # 1 GiB in bytes
HEAP_GIB = 32 # Maximum heap size per JVM
MAX_ANALYSES = 4 # Maximum concurrent analyses
RESERVE = 8 * GIB # Reserve at least 8 GiB for native memory, including NuSMV and the OS, to avoid OOM kills.
LOG_LOCK = threading.Lock()
STEP_LOGS = {
    1: "01_generation.log",
    2: "02_base_analysis.log",
    3: "03_random4atgt.log",
    4: "04_optimization.log",
    5: "05_derived_analysis.log",
}


def step_log(step, message, attempt=None):
    """Append a whole attempt to its step log without interleaving parallel workers."""
    path = ROOT / "logs" / STEP_LOGS[step]
    path.parent.mkdir(parents=True, exist_ok=True)
    with LOG_LOCK, path.open("a", encoding="utf-8") as output:
        output.write(f"\n[{datetime.now().isoformat(timespec='seconds')}] {message}\n")
        if attempt is not None:
            for log in sorted(attempt.rglob("*.log")):
                output.write(f"\n--- {log.relative_to(ROOT)} ---\n")
                with log.open(encoding="utf-8", errors="replace") as source:
                    shutil.copyfileobj(source, output)
                output.write("\n")


@contextmanager
def step(number, name):
    """Record each start, completion, or interruption, including resumed runs."""
    step_log(number, f"START {name}")
    try:
        yield
    except BaseException as error:
        step_log(number, f"FAILED {name}: {type(error).__name__}: {error}")
        raise
    else:
        step_log(number, f"COMPLETED {name}")


def step_number(phase, approach):
    """Map each job to its corresponding experimental step."""
    if phase == "generation":
        return 1
    if phase == "analysis":
        return 2 if approach in BASE_APPROACHES else 5
    return 3 if approach == "random4atgt" else 4


def available_memory():
    """Available physical RAM, also respecting Linux container memory limits."""
    fields = dict(line.split(":", 1) for line in Path("/proc/meminfo").read_text().splitlines())
    available = int(fields["MemAvailable"].split()[0]) * 1024
    for limit, used in (("memory.max", "memory.current"),
                        ("memory/memory.limit_in_bytes", "memory/memory.usage_in_bytes")):
        try:
            cgroup = Path("/sys/fs/cgroup")
            available = min(available, int((cgroup / limit).read_text()) - int((cgroup / used).read_text()))
        except (OSError, ValueError):  # Unlimited cgroup, or not running in a container.
            pass
    return max(0, available)


def stop_process(process):
    """Stop the process group, including any Java and native children."""
    try:
        os.killpg(process.pid, signal.SIGKILL)
    except ProcessLookupError:
        pass
    process.wait()


class MemoryBudget:
    """Reserve worst-case heaps before launching, rather than counting JVMs alone."""

    def __init__(self):
        """Set the initial memory budget and coordinate concurrent workers."""
        self.capacity = (available_memory() - RESERVE) * 9 // 10
        self.reserved = 0
        self.condition = threading.Condition()
        self.stopping = threading.Event()

    def run(self, command, *, cwd, env, stdout, stderr, jvms=1):
        """Reserve memory, run an isolated process group, and release the reservation."""
        # EvoAvalla has a runner, an EvoSuite master, and an EvoSuite client.
        # Leave another 4 GiB per job for native memory (including NuSMV).
        heap = HEAP_GIB
        cost = (jvms * heap + 4) * GIB
        if cost > self.capacity:
            raise RuntimeError("Insufficient RAM for this stage; free memory and rerun the script")
        with self.condition:
            while self.reserved + cost > self.capacity or available_memory() < cost + RESERVE:
                if self.stopping.is_set():
                    raise RuntimeError("Pipeline interrupted")
                self.condition.wait(timeout=1)
            if self.stopping.is_set():
                raise RuntimeError("Pipeline interrupted")
            self.reserved += cost
        process = None
        try:
            env = env.copy()
            for name in ("JAVA_TOOL_OPTIONS", "JDK_JAVA_OPTIONS", "_JAVA_OPTIONS"):
                env.pop(name, None)
            java_temp = Path(cwd) / ".java_tmp"
            java_temp.mkdir(exist_ok=True)
            # _JAVA_OPTIONS also overrides explicit -Xmx arguments of child JVMs.
            env["_JAVA_OPTIONS"] = (f'-Xmx{heap}g -XX:+ExitOnOutOfMemoryError '
                                    f'-Djava.io.tmpdir="{java_temp.as_posix()}"')
            if jvms == 3:
                # EvoAvalla uses Log4j 2; its default stdout is silenced by the runner.
                config = Path(cwd) / "log4j2.xml"
                config.write_text('<Configuration><Appenders><Console name="err" target="SYSTEM_ERR">'
                                  '<PatternLayout pattern="%level %logger - %msg%n%throwable"/>'
                                  '</Console></Appenders><Loggers><Root level="info">'
                                  '<AppenderRef ref="err"/></Root></Loggers></Configuration>', encoding="utf-8")
                env["_JAVA_OPTIONS"] += f' -Dlog4j.configurationFile="{config.as_uri()}"'
            stdout.write(f"\nMemory: heap {heap} GiB/JVM; reservation {cost // GIB} GiB\n")
            stdout.flush()
            process = subprocess.Popen(command, cwd=cwd, env=env, stdout=stdout, stderr=stderr,
                                       start_new_session=True)
            while process.poll() is None:
                if self.stopping.is_set() or available_memory() < RESERVE // 2:
                    self.stopping.set()
                    raise RuntimeError("Interrupted or less than 4 GiB RAM available; incomplete jobs will be retried")
                time.sleep(0.5)
            return subprocess.CompletedProcess(command, process.returncode)
        finally:
            if process is not None:
                stop_process(process)
            with self.condition:
                self.reserved -= cost
                self.condition.notify_all()


def save_json(path, value):
    """Atomically publish a checkpoint after its output is ready."""
    path.parent.mkdir(parents=True, exist_ok=True)
    temporary = path.with_suffix(".tmp")
    temporary.write_text(json.dumps(value, indent=2) + "\n", encoding="utf-8")
    temporary.replace(path)


def remove_work(path):
    """Remove an uncommitted output inside the pipeline directory."""
    # Only remove pipeline-owned descendants, never external input directories.
    resolved = path.resolve()
    if ROOT.resolve() not in resolved.parents:
        raise ValueError(f"Refusing to remove {path}")
    if path.exists():
        shutil.rmtree(path)


def prepare_inputs():
    """Read the stable model list and the JDK path from the existing configuration."""
    models = [line.split("//", 1)[0].strip().replace("\\", "/")
              for line in (HERE / "model_list.txt").read_text(encoding="utf-8-sig").splitlines()]
    models = [line for line in models if line]
    config = (DATA / "generation_config.yaml").read_text(encoding="utf-8")
    jdk = re.search(r'''(?m)^\s*jdk_path:\s*["']?([^"'\r\n#]+)''', config).group(1).strip()
    return {"models": models, "evosuite_jdk": jdk}


def metadata_time(suite):
    """Read the execution time recorded in a suite's metadata."""
    text = (suite / "metadata.yaml").read_text(encoding="utf-8")
    return float(re.search(r"(?m)^exec_time_ms:\s*(\S+)", text).group(1))


def normalize_paths(suite, model):
    """Point scenario and metadata references to the stable repository model."""
    # Suites are also used from temporary directories: point to the stable model.
    asm_path = (ASM_EXAMPLES / model).as_posix()
    metadata = suite / "metadata.yaml"
    text = metadata.read_text(encoding="utf-8")
    metadata.write_text(re.sub(r"(?m)^asm_path:.*$", lambda m: "asm_path: " + asm_path, text), encoding="utf-8")
    for path in suite.glob("*.avalla"):
        text = path.read_text(encoding="utf-8")
        path.write_text(re.sub(r"(?m)^[ \t]*load[ \t]+[^\r\n]+", lambda m: "load " + asm_path, text), encoding="utf-8")


def run_shell(memory, work, attempt, arguments, marker=None, jvms=1):
    """Run an existing shell command and retain its logs for this attempt."""
    try:
        with (attempt / "process.log").open("w", encoding="utf-8") as log:
            log.write("run.sh " + " ".join(arguments) + "\n")
            log.flush()
            result = memory.run(["bash", "run.sh"] + arguments, cwd=str(work), env=os.environ.copy(),
                                stdout=log, stderr=subprocess.STDOUT, jvms=jvms)
    finally:
        for path in work.glob("*.log"):
            shutil.copy2(path, attempt / path.name)
    oom, completed = False, marker is None
    for path in attempt.glob("*.log"):
        with path.open(encoding="utf-8", errors="replace") as log:
            for line in log:
                oom |= bool(re.search(r"\bOutOfMemoryError\b|Cannot allocate memory|insufficient memory|Could not reserve enough|"
                                      r"(?i:out of memory|memory allocation fail|memory exhausted|std::bad_alloc)", line))
                completed |= marker is not None and marker in line
    if result.returncode or oom:
        raise RuntimeError(f"Process failed (exit {result.returncode}); see {attempt}")
    if not completed:
        raise RuntimeError(f"Completion marker missing; see {attempt}")


def generation_config(work, model, approach, jdk):
    """Write the isolated per-model configuration for ATGT or EvoAvalla."""
    # JSON strings are also YAML strings; no extra Python YAML dependency.
    quote = json.dumps
    asm_root = ASM_EXAMPLES
    if approach == "atgt":
        # ATGT writes .smv files beside models; isolate those native-solver files too.
        asm_root = work / "asm_examples"
        shutil.copytree(ASM_EXAMPLES, asm_root)
    config = f"""input:
  mode: single
  source_file: {quote((asm_root / model).as_posix())}
output:
  target_folder: {quote(work.as_posix() + '/generated')}
algorithms:
  random:
    run: false
  atgt:
    run: {str(approach == 'atgt').lower()}
    also_run_old_version: false
  evoavalla:
    run: {str(approach == 'evoavalla').lower()}
    choose_mode: noShuffle
    jdk_path: {quote(jdk)}
    budget: 60
"""
    (work / "generation_config.yaml").write_text(config, encoding="utf-8")


def job(memory, info, phase, approach, index, model):
    """Run or resume one model and phase, publishing only complete results.

    memory: memory budget and process runner.
    info: model list and EvoAvalla JDK path.
    phase: generation, analysis, or derivation.
    approach: approach name, such as random, atgt, or check_opt_random.
    index: model's position in the list, used as the suite name prefix.
    model: model path relative to asm_examples/.
    """
    suite_name = f"{index:03d}_{Path(model).stem}"
    suite_logs = ROOT / "logs" / phase / approach / suite_name
    previous = set(suite_logs.glob("attempt_*")) if suite_logs.exists() else set()
    label = f"{phase} {approach}/{suite_name}"
    number = step_number(phase, approach)
    try:
        run_job(memory, info, phase, approach, index, model)
    except BaseException as error:
        outcome = f"FAILED {label}: {type(error).__name__}: {error}"
        raise
    else:
        outcome = f"COMPLETED {label}" if set(suite_logs.glob("attempt_*")) - previous else f"SKIPPED {label} (checkpoint)"
    finally:
        attempts = set(suite_logs.glob("attempt_*")) - previous if suite_logs.exists() else set()
        if attempts:
            for attempt in sorted(attempts):
                step_log(number, outcome, attempt)
        else:
            step_log(number, outcome)


def run_job(memory, info, phase, approach, index, model):
    """Run one suite in an isolated workspace and save its checkpoint."""
    suite_name = f"{index:03d}_{Path(model).stem}"
    checkpoint = ROOT / "state" / phase / approach / (suite_name + ".json")
    destination = (ANALYZED if phase == "analysis" else ORIGINAL) / approach / suite_name
    if checkpoint.exists():
        if not (destination / "metadata.yaml").is_file():
            raise RuntimeError(f"Completed output is missing: {destination}")
        if phase == "analysis":
            analysis.read_result(ROOT / "logs" / phase / approach / suite_name / "data.csv")
        return
    if memory.stopping.is_set():
        raise RuntimeError("Pipeline interrupted")
    logs = ROOT / "logs" / phase / approach / suite_name
    logs.mkdir(parents=True, exist_ok=True)
    attempt = Path(tempfile.mkdtemp(prefix="attempt_", dir=str(logs)))
    print(f"{phase}: {approach}/{suite_name}", flush=True)
    with tempfile.TemporaryDirectory(prefix=".work_", dir=str(ROOT)) as temporary:
        with tempfile.TemporaryDirectory(prefix=".output_", dir=str(ROOT)) as output_temp:
            work, output = Path(temporary), Path(output_temp)
            try:
                for path in DATA.iterdir():
                    if path.suffix in (".jar", ".sh"):
                        # Inputs and workspaces share a filesystem; links avoid copying JARs per suite.
                        os.link(path, work / path.name)
                (work / "model.txt").write_text(model + "\n", encoding="utf-8")
                asm = ASM_EXAMPLES.as_posix()
                result = None
                if phase == "generation":
                    if approach == "random":
                        run_shell(memory, work, attempt,
                                  ["iterative-rnd-generation", "generated", asm, "model.txt", "100"], "Generation completed.")
                        generated = work / "generated" / "iterativerandomtests"
                    else:
                        generation_config(work, model, approach, info["evosuite_jdk"])
                        shutil.copy2(work / "generation_config.yaml", attempt / "generation_config.yaml")
                        run_shell(memory, work, attempt, ["generation", "1.2.0", "MONOTONIC_GA"],
                                  "Test generation completed", jvms=3 if approach == "evoavalla" else 1)
                        generated = work / "generated" / ("atgttests" if approach == "atgt" else "evoavallatests")
                    suites = list(generated.iterdir())
                    if len(suites) != 1:
                        raise RuntimeError(f"Expected one generated suite in {generated}")
                    produced = suites[0]
                elif phase == "analysis":
                    (logs / "data.csv").unlink(missing_ok=True)
                    outcome = analysis.run_suite(work, approach, ORIGINAL / approach / suite_name,
                                                 attempt / "analysis", run_process=memory.run)
                    status, details, elapsed, result = outcome
                    if result is not None:
                        header, row = result
                        if row[header.index("approach")] != approach or row[header.index("asm_name")] != Path(model).stem:
                            raise ValueError("Analysis row does not match the requested approach/model")
                        # Publish complete rows; never merge an incomplete or OOM result.
                        temporary_csv = logs / "data.tmp"
                        shutil.copy2(attempt / "analysis" / "data.csv", temporary_csv)
                        temporary_csv.replace(logs / "data.csv")
                    # Mutation runs after filtering/coverage: its error is a recorded
                    # experimental result, and the validated suite is still usable.
                    if status not in ("OK", "NO_VALID_SCENARIOS", "MUTATION_ERROR", "MUTATION_ERR"):
                        raise RuntimeError(f"Analysis {status}: {details}; see {attempt}")
                    produced = work / approach / suite_name
                else:
                    prefix = next((p for p in VARIANTS if approach.startswith(p)), "")
                    base = "atgt" if approach == "random4atgt" else approach[len(prefix):]
                    source = ANALYZED / base / suite_name
                    analyzed = json.loads((ROOT / "state" / "analysis" / base / (suite_name + ".json")).read_text())
                    produced = output / approach / suite_name
                    produced.mkdir(parents=True)
                    if analyzed["status"] == "NO_VALID_SCENARIOS":
                        # Preserve a row for each model, without making valid derivatives of a failed input.
                        text = (source / "metadata.yaml").read_text(encoding="utf-8")
                        (produced / "metadata.yaml").write_text(
                            re.sub(r"(?m)^exec_time_ms:.*$", "exec_time_ms: NaN", text), encoding="utf-8")
                        (attempt / "skipped.log").write_text("Source analysis: NO_VALID_SCENARIOS; no usable input suite.\n")
                    elif approach == "random4atgt":
                        shutil.copytree(source, work / "atgt" / suite_name)
                        run_shell(memory, work, attempt, ["rnd-generation", ".", asm, "model.txt", "--folders", "atgt"])
                        shutil.copytree(work / "random4atgt" / suite_name, produced, dirs_exist_ok=True)
                        if not math.isfinite(metadata_time(produced)):
                            raise RuntimeError("Random copy failed; see " + str(attempt))
                    elif prefix in ("opt_", "check_opt_"):
                        shutil.copytree(source, work / approach / suite_name)
                        run_shell(memory, work, attempt,
                                  ["optimizer", (work / approach).as_posix(), (output / approach).as_posix(),
                                   asm, "both" if prefix == "opt_" else "check"], "Optimization completed.")
                        expected = {p.stem + "_optimized.avalla" for p in source.glob("*.avalla")}
                        if expected != {p.name for p in produced.glob("*.avalla")} or not math.isfinite(metadata_time(produced)):
                            raise RuntimeError("Incomplete optimization; see " + str(attempt))
                    else:
                        optimized = ORIGINAL / ("check_opt_" + base) / suite_name if prefix == "random_check_opt_" else None
                        plan = checks.plan_suite(source, optimized)
                        shutil.copytree(source, produced, dirs_exist_ok=True)
                        rng = random.Random(42 + index * 3 + BASE_APPROACHES.index(base))
                        with (attempt / "check_removal.log").open("w", encoding="utf-8") as log:
                            for relative, text, indices, remaining in plan:
                                reduced = checks.remove_checks(text, indices, len(indices) - remaining, rng)
                                with (produced / relative).open("w", encoding="utf-8", newline="") as handle:
                                    handle.write(reduced)
                                log.write(f"{relative}: {len(indices)} -> {remaining} checks\n")
                metadata_time(produced)  # Missing or malformed metadata must never be checkpointed.
                normalize_paths(produced, model)
                destination.parent.mkdir(parents=True, exist_ok=True)
                remove_work(destination)  # An interrupted publication may have left an uncommitted output.
                shutil.move(str(produced), str(destination))
                state = {"output": str(destination.relative_to(ROOT))}
                if result is not None:
                    header, row = result
                    state["status"] = row[header.index("status")]
                save_json(checkpoint, state)  # Publish output first, checkpoint last.
            except BaseException as error:
                (attempt / "failure.log").write_text(f"{type(error).__name__}: {error}\n", encoding="utf-8")
                raise


def combine_csv():
    """Rebuild the combined CSV from the latest complete per-suite rows."""
    temporary = ROOT / "data.tmp"
    header = None
    with temporary.open("w", encoding="utf-8", newline="") as handle:
        writer = csv.writer(handle)
        for path in sorted((ROOT / "logs" / "analysis").glob("*/*/data.csv")):
            columns, row = analysis.read_result(path)
            if header is None:
                header = columns
                writer.writerow(header)
            if columns != header:
                raise ValueError(f"Incompatible CSV header: {path}")
            writer.writerow(row)
    temporary.replace(ROOT / "data.csv")


def analyze_approaches(memory, info, approaches):
    """Analyze suites in parallel and report failures before the next phase."""
    errors = []
    executor = ThreadPoolExecutor(max_workers=min(MAX_ANALYSES, os.cpu_count() or 1))
    try:
        futures = [executor.submit(job, memory, info, "analysis", approach, index, model)
                   for approach in approaches for index, model in enumerate(info["models"])]
        for future in as_completed(futures):
            try:
                future.result()
            except Exception as error:
                errors.append(str(error))
                print(error, file=sys.stderr, flush=True)
                if memory.stopping.is_set():
                    for pending in futures:
                        pending.cancel()
                    break
    except BaseException:
        memory.stopping.set()
        raise
    finally:
        executor.shutdown(wait=True, cancel_futures=True)
        combine_csv()
    if errors:
        raise RuntimeError(f"{len(errors)} incomplete analyses; rerun to retry only those suites")


def main():
    """Execute the generation, analysis, derivation, and final analysis stages."""
    if len(sys.argv) != 1:
        raise ValueError("No arguments: python3 run_pipeline.py")
    ROOT.mkdir(exist_ok=True)
    info = prepare_inputs()
    memory = MemoryBudget()
    def interrupted(signum, frame):
        """Turn SIGTERM into an interruption handled by the normal cleanup."""
        raise KeyboardInterrupt(f"Signal {signum}")
    previous_handler = signal.signal(signal.SIGTERM, interrupted)
    print(f"Output: {ROOT}\nModels: {len(info['models'])}; RAM budget: {memory.capacity / GIB:.1f} GiB", flush=True)
    try:
        # Finish and analyze all base suites before creating any derivatives:
        # analysis removes invalid scenarios from its isolated copy.
        with step(1, "base generation"):
            for approach in BASE_APPROACHES:
                for index, model in enumerate(info["models"]):
                    job(memory, info, "generation", approach, index, model)
        with step(2, "base analysis"):
            analyze_approaches(memory, info, BASE_APPROACHES)
        # The order also ensures check-only optimization exists before random removal.
        derived = ["random4atgt"] + [prefix + base for prefix in VARIANTS for base in BASE_APPROACHES]
        with step(3, "random for analyzed ATGT"):
            for index, model in enumerate(info["models"]):
                job(memory, info, "derivation", "random4atgt", index, model)
        with step(4, "optimizations"):
            for approach in derived[1:]:
                for index, model in enumerate(info["models"]):
                    job(memory, info, "derivation", approach, index, model)
        with step(5, "derived suite analysis"):
            analyze_approaches(memory, info, derived)
    finally:
        memory.stopping.set()
        signal.signal(signal.SIGTERM, previous_handler)
        combine_csv()
    print(f"Pipeline completed. Scenarios, analyzed suites, logs and data.csv: {ROOT}", flush=True)


if __name__ == "__main__":
    try:
        main()
    except (Exception, KeyboardInterrupt) as error:
        print(f"Stopped: {error}\nRerun the same command to resume.", file=sys.stderr)
        sys.exit(1)
