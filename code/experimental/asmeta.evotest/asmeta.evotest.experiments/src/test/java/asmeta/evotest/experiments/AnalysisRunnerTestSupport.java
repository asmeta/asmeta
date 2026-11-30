package asmeta.evotest.experiments;

import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import org.asmeta.simulator.Environment;
import org.asmeta.simulator.RuleEvaluator;
import org.asmeta.xt.validator.RuleEvalWCov;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.io.TempDir;

import asmeta.evotest.experiments.utils.CsvManager;
import asmeta.evotest.experiments.utils.YamlManager;

abstract class AnalysisRunnerTestSupport {

	@TempDir
	Path directory;
	private final PrintStream previousOut = System.out;
	private final Environment.TimeMngt previousManagement = Environment.timeMngt;
	private final java.time.temporal.ChronoUnit previousUnit = Environment.currentTimeUnit;
	private final int previousDelta = Environment.auto_increment_delta;

	@AfterEach
	void restoreState() {
		System.setOut(previousOut);
		Environment.timeMngt = previousManagement;
		Environment.currentTimeUnit = previousUnit;
		Environment.auto_increment_delta = previousDelta;
		RuleEvalWCov.reset();
		RuleEvaluator.macros.clear();
	}

	Path model(String name, String libraryName, String body) throws Exception {
		Path library = Path.of("../../../../asm_examples/STDL/" + libraryName + ".asm").toAbsolutePath().normalize();
		Path model = directory.resolve(name + ".asm");
		Files.writeString(model, "asm " + name + "\nimport " + library.toString().replace('\\', '/') + "\n" + body);
		return model;
	}

	Path suite(String name, Path model, String... scenarios) throws Exception {
		Path run = directory.resolve(name);
		Path suite = Files.createDirectories(run.resolve("randomtests/suite"));
		YamlManager.write(suite.toString(), model.getFileName().toString().replace(".asm", ""), model.toString(), 1, "test");
		for (int i = 0; i < scenarios.length; i++) {
			Files.writeString(suite.resolve("scenario" + i + ".avalla"),
					"scenario s" + i + "\nload " + model.toString().replace('\\', '/') + "\n" + scenarios[i]);
		}
		return run;
	}

	Map<String, String> analyze(Path run) throws Exception {
		RuleEvalWCov.reset();
		AnalysisRunner.main(new String[] {run.toString()});
		var csv = CsvManager.readCsv(run.resolve("data.csv").toString());
		Map<String, String> result = new HashMap<>();
		for (int i = 0; i < csv.getFirst().length; i++) {
			result.put(csv.getFirst()[i], csv.get(1)[i]);
		}
		return result;
	}
}
