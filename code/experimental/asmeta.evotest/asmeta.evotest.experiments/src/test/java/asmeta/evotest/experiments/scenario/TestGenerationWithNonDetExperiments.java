package asmeta.evotest.experiments.scenario;

import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.file.DirectoryNotEmptyException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

import org.apache.commons.io.output.CloseShieldOutputStream;
import org.apache.commons.io.output.TeeOutputStream;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.apache.log4j.Level;
import org.apache.log4j.Logger;
import org.apache.logging.log4j.core.config.Configurator;
import org.asmeta.atgt.rndgenerator.AsmTestGeneratorBySimulation;
import org.asmeta.nusmv.main.AsmetaSMV;
import org.asmeta.xt.validator.AsmetaV;
import org.asmeta.xt.validator.ValidationResults;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Isolated;

@Isolated
class TestGenerationWithNonDetExperiments {

	private static final Path MODEL_LIST = Path.of("data/test/model_list_choose.txt");
	private static final Path ASM_EXAMPLES = Path.of("../../../../asm_examples");
	private static final Path OUTPUT = Path.of("scenarios", "nondeterminism_generation");

	@TempDir
	Path temporaryScenarios;

	@Test
	@Tag("TestToMavenSkip")
	void testATGT() throws IOException {
		runGeneration("ATGT", List.of(Map.entry("", true)), null, true);
	}

	@Test
	@Tag("TestToMavenSkip")
	void testRandom() throws IOException {
		runGeneration("Random",
				List.of(Map.entry("shuffle", true), Map.entry("noShuffle", true), Map.entry("noShuffle", false)), null,
				false);
	}

	private static final String JDK_PATH = "C:/Program Files/Java/jdk-9.0.4";

	@Test
	@Tag("TestToMavenSkip")
	void testEvoAvalla() throws IOException {
		runGeneration("EvoAvalla",
				List.of(Map.entry("pick", true), Map.entry("noShuffle", false), Map.entry("flaky", true)), null, false);
	}

//	@Test
//	@Tag("TestToMavenSkip")
//	void testATGTSimpleChooseInt() throws IOException {
//		runGeneration("ATGT", List.of(Map.entry("", true)),
//				Path.of("../../../extensions/asmeta.atgt/asmeta.atgt.test/examples/simplechooseInt.asm"), true);
//	}
//
//	@Test
//	@Tag("TestToMavenSkip")
//	void testRandomSimpleChooseInt() throws IOException {
//		runGeneration("Random", List.of(Map.entry("shuffle", true), Map.entry("noShuffle", true), Map.entry("noShuffle", false)),
//				Path.of("../../../extensions/asmeta.atgt/asmeta.atgt.test/examples/simplechooseInt.asm"), true);
//	}
//
//	@Test
//	@Tag("TestToMavenSkip")
//	void testEvoAvallaSimpleChooseInt() throws IOException {
//		runGeneration("EvoAvalla", List.of(Map.entry("pick", true), Map.entry("noShuffle", false),	Map.entry("flaky", true)),
//				Path.of("../../../extensions/asmeta.atgt/asmeta.atgt.test/examples/simplechooseInt.asm"), true);
//	}

	/**
	 * Run generation and validation for a given generator type and a list of
	 * options.
	 * 
	 * @param generator     The generator to use (i.e., "ATGT", "Random",
	 *                      "EvoAvalla").
	 * @param runs          The generator mode and validation shuffle option for
	 *                      each run.
	 * @param singleModel   The model to use, or null to read the model list.
	 * @param saveScenarios Whether to keep the generated Avalla scenarios after
	 *                      validation.
	 * @throws IOException If an I/O error occurs during the process.
	 */
	private void runGeneration(String generator, List<Map.Entry<String, Boolean>> runs, Path singleModel,
			boolean saveScenarios) throws IOException {
		generator = generator.toLowerCase(Locale.ROOT);
		// Get the model list or the single model
		List<String> models;
		if (singleModel == null) {
			models = Files.readAllLines(MODEL_LIST).stream().map(String::strip)
					.filter(line -> !line.isEmpty() && !line.startsWith("//")).toList();
		} else {
			models = List.of(singleModel.toAbsolutePath().normalize().toString());
		}

		String reportName = generator;
		if (singleModel != null)
			reportName += "_" + singleModel.getFileName().toString().replaceFirst("\\.asm$", "");
		Files.createDirectories(OUTPUT);
		Path output = (saveScenarios ? OUTPUT.resolve(reportName) : temporaryScenarios).toAbsolutePath();
		Path reportPath = OUTPUT.resolve(reportName + "_report.txt").toAbsolutePath();

		PrintStream out = System.out;
		PrintStream err = System.err;

		try (OutputStream report = Files.newOutputStream(reportPath);
				PrintStream reportOut = new PrintStream(new TeeOutputStream(CloseShieldOutputStream.wrap(out), report),
						true, out.charset());
				PrintStream silent = new PrintStream(OutputStream.nullOutputStream())) {
			Logger.getLogger("org.asmeta.parser").setLevel(Level.OFF);
			Logger.getLogger("org.asmeta.simulator").setLevel(Level.OFF);
			Logger.getLogger("org.asmeta.xt.validator").setLevel(Level.OFF);
			Logger.getLogger("org.asmeta.atgt").setLevel(Level.OFF);
			Logger.getLogger("org.asmeta.nusmv").setLevel(Level.OFF);
			Logger.getLogger("atgt").setLevel(Level.OFF);
			if (generator.equals("evoavalla")) {
				Configurator.setLevel("asmeta.evotest.evoasmetatg", org.apache.logging.log4j.Level.OFF);
				Configurator.setLevel("asmeta.asmetal2java", org.apache.logging.log4j.Level.OFF);
				Configurator.setLevel("asmeta.evotest.junit2avalla", org.apache.logging.log4j.Level.OFF);
				System.setProperty("asmeta.evotest.evosuite.quiet", "true");
			}
			System.setOut(silent);
			System.setErr(silent);
			boolean random = generator.equals("random");
			if (random)
				AsmTestGeneratorBySimulation.THROW_EXCEPTION_WHEN_ERROR_FOUND = false;
			reportOut.println("Report: " + reportPath);
			StringBuilder summary = new StringBuilder("\nFinal summary\n");

			for (Map.Entry<String, Boolean> run : runs) {
				String mode = run.getKey();
				boolean shuffleValidation = run.getValue();
				String label = (generator + " " + mode).stripTrailing() + " (validation shuffle=" + shuffleValidation
						+ ")";
				reportOut.printf("%n===== %s =====%n%n", label);
				Path runDir = output.resolve("validation-" + shuffleValidation + (mode.isEmpty() ? "" : "-" + mode));
				int totalGenerated = 0;
				int totalPassed = 0;
				int completedModels = 0;
				for (int i = 0; i < models.size(); i++) {
					String model = models.get(i);
					Path targetDir = null;
					reportOut.printf("[%s] Processing %d/%d %s%n", label, i + 1, models.size(), model);
					StringBuilder problems = new StringBuilder();
					boolean completed = false;
					boolean generationStarted = false;
					try {
						Path asm = ASM_EXAMPLES.resolve(model).toAbsolutePath().normalize();
						String modelName = asm.getFileName().toString().replaceFirst("\\.asm$", "");
						targetDir = runDir.resolve(modelName);
						String target = Files.createDirectories(targetDir).toString();
						// Only validate scenarios from the current run.
						try (var previous = Files.newDirectoryStream(targetDir, "*" + AsmetaV.SCENARIO_EXTENSION)) {
							for (Path scenario : previous) {
								if (Files.isRegularFile(scenario))
									Files.delete(scenario);
							}
						}
						generationStarted = true;
						String asmPath = asm.toString();
						switch (generator) {
						case "atgt" -> {
							boolean translable = false;
							// translate the model to NuSMV to see if it is valid
							try {
								AsmetaSMV asmetaSMV = new AsmetaSMV(asmPath);
								asmetaSMV.translation();
								asmetaSMV.createNuSMVfile();
								translable = true;
							} catch (Throwable e) {
								problems.append("  Translation to NuSMV failed: ")
										.append(ExceptionUtils.getRootCauseMessage(e).lines().findFirst().orElse(""))
										.append('\n');
							}
							// Run ATGT generation and validation
							if (translable)	ScenarioGenerator.runATGT(asmPath, target);
						}
						case "random" -> ScenarioGenerator.runRandom(asmPath, target, 10, 10, mode.equals("shuffle"));
						case "evoavalla" ->
							ScenarioGenerator.runEvoAvalla(asmPath, target, JDK_PATH, 2, "1.2.0", mode, "MONOTONIC_GA");
						default -> throw new IllegalArgumentException("Unknown generator: " + generator);
						}
						completed = true;
					} catch (Throwable failure) {
						problems.append("  Generation failed: ")
								.append(ExceptionUtils.getRootCauseMessage(failure).lines().findFirst().orElse(""))
								.append('\n');
					}

					List<Path> scenarios = List.of();
					try {
						if (generationStarted) {
							try (Stream<Path> files = Files.list(targetDir)) {
								scenarios = files.filter(Files::isRegularFile)
										.filter(path -> path.toString().endsWith(AsmetaV.SCENARIO_EXTENSION)).sorted()
										.toList();
							}
							if (scenarios.isEmpty())
								Files.deleteIfExists(targetDir);
						}
					} catch (DirectoryNotEmptyException e) {
						problems.append("  Kept the model directory because it contains other files\n");
					} catch (Throwable failure) {
						completed = false;
						problems.append("  Could not list generated scenarios: ")
								.append(ExceptionUtils.getRootCauseMessage(failure).lines().findFirst().orElse(""))
								.append('\n');
					}
					if (completed && random && scenarios.size() != 10) {
						completed = false;
						problems.append("  Expected ").append(10).append(" Avalla scenarios\n");
					}
					if (completed && scenarios.isEmpty())
						problems.append("  No Avalla scenarios produced\n");

					int passed = 0;
					for (Path scenario : scenarios) {
						try {
							if (random) {
								try (Stream<String> lines = Files.lines(scenario)) {
									lines.filter(line -> line.startsWith("//// Error during simulation:")).findFirst()
											.ifPresent(line -> problems.append("  ").append(scenario.getFileName())
													.append(" - ").append(line.substring(5)).append('\n'));
								}
							}
							ValidationResults execValidation = AsmetaV.execValidation(scenario.toString(), AsmetaV.doNotcomputeCoverage,
									shuffleValidation);
							if (execValidation.failedScenarios.isEmpty()) {
								passed++;
							} else {
								problems.append("  Validation failed: ").append(scenario.getFileName()).append('\n');
							}
						} catch (Throwable failure) {
							problems.append("  Error during validation: ").append(scenario.getFileName()).append(" - ")
									.append(ExceptionUtils.getRootCauseMessage(failure).lines().findFirst().orElse(""))
									.append('\n');
						}
					}

					int generated = scenarios.size();
					if (completed && generated > 0) {
						completedModels++;
						totalGenerated += generated;
						totalPassed += passed;
					}
					String result = String.format("%s: generated=%d, passed=%d, failed=%d", model, generated, passed,
							generated - passed) + ", generation completed=" + completed;
					reportOut.println(result);
					reportOut.print(problems);
					reportOut.println();
				}

				reportOut.println();
				summary.append(String.format(
						"%n%s%n%d/%d specifications generated successfully%n"
								+ "For those %d specifications: %d scenarios, %d passed, %d failed%n",
						label, completedModels, models.size(), completedModels, totalGenerated, totalPassed,
						totalGenerated - totalPassed));
			}
			// Print the summary only if generating from the model list
			if (singleModel == null)
				reportOut.print(summary);
		} finally {
			System.setOut(out);
			System.setErr(err);
		}
	}
}
