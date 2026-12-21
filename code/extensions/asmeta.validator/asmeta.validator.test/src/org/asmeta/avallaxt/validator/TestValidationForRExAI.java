package org.asmeta.avallaxt.validator;

import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.apache.log4j.Level;
import org.apache.log4j.Logger;
import org.asmeta.parser.ASMParser;
import org.asmeta.xt.validator.AsmetaFromAvallaBuilder;
import org.asmeta.xt.validator.AsmetaV;
import org.asmeta.xt.validator.RuleDeclarationUtils;
import org.asmeta.xt.validator.RuleEvalWCov;
import org.asmeta.xt.validator.ValidationResult;
import org.asmeta.xt.validator.mutationscore.MutationScoreExecutor;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Isolated;

import asmeta.AsmCollection;

@Isolated
public class TestValidationForRExAI {

	@Test
	@Tag("TestToMavenSkip")
	void printCoverageAndMutationScores(@TempDir Path tempDir) throws Exception {
		Path base = Path.of("scenariosforexamples/rexai").toAbsolutePath();
		record Model(String folder, String asm, String... scenarios) {
		}
		List<Model> models = List.of(
				new Model("Ground Model", "LandingSet.asm", "counter_order.avalla", "counter_order_gear.avalla",
						"outgoing.avalla", "retraction.avalla"),
				new Model("First Refinement", "LandingSetRefined.asm", "retraction.avalla", "reversal.avalla"),
				new Model("Second Refinement", "LandingSetSensors.asm", "outgoing.avalla", "retraction.avalla",
						"reversal.avalla"),
				new Model("Third Refinement", "LandingSetThree.asm", "ground.avalla", "reversal.avalla",
						"sequence.avalla"),
				new Model("Fourth Refinement", "LandingSetMonitoring.asm", "blocked_door.avalla", "sequence.avalla"));

		PrintStream output = System.out;
		Logger rootLog = Logger.getRootLogger();
		try (PrintStream quiet = new PrintStream(OutputStream.nullOutputStream())) {
			System.setOut(quiet);
			rootLog.setLevel(Level.OFF);
			MutationScoreExecutor executor = MutationScoreExecutor.createTempExecutor();
			for (Model model : models) {
				Path folder = base.resolve(model.folder());
				AsmCollection asm = ASMParser.setUpReadAsm(folder.resolve("model").resolve(model.asm()).toFile());
				// Each specification has a single rule declaration (the main rule), so main
				// rule coverage is model coverage.
				String mainRule = RuleDeclarationUtils.getCompleteName(asm.getMain().getMainrule());
				Set<Integer> coveredInAll = new HashSet<>();
				Set<Integer> killedInAll = new HashSet<>();
				int totalRules = 0;
				List<AsmCollection> mutants = executor.generateMutants(asm).values().stream().flatMap(List::stream)
						.toList();
				for (String name : model.scenarios()) {
					String scenario = folder.resolve("scenarios").resolve(name).toString();
					RuleEvalWCov.reset();
					AsmetaFromAvallaBuilder builder = new AsmetaFromAvallaBuilder(scenario, tempDir.toFile());
					builder.save();
					ValidationResult validation = AsmetaV.executeAsmetaFromAvalla(AsmetaV.computeCoverage,
							new HashMap<>(), builder.getTempAsmPath(), true);
					if (!validation.isCheckSucceeded()) {
						output.printf("%s / %s | FAILED%n", model.folder(), name);
						continue;
					}

					totalRules = validation.getTotalRules(mainRule);
					Set<Integer> coveredInScenario = validation.getCoveredRules(mainRule);
					coveredInAll.addAll(coveredInScenario);
					int coveredRules = coveredInScenario.size();
					Set<Integer> killedInScenario = executor.computeMutationScore(mutants, scenario);
					killedInAll.addAll(killedInScenario);
					int killed = killedInScenario.size();
					output.printf(Locale.US,
							"%s / %s | Rule coverage: %d/%d (%.2f%%) | Mutation score: %d/%d (%.2f%%)%n",
							model.folder(), name, coveredRules, totalRules, 100.0 * coveredRules / totalRules, killed,
							mutants.size(), 100.0 * killed / mutants.size());
				}
				output.printf(Locale.US,
						"%s | Total rule coverage: %d/%d (%.2f%%) | Total mutation score: %d/%d (%.2f%%)%n",
						model.folder(), coveredInAll.size(), totalRules, 100.0 * coveredInAll.size() / totalRules,
						killedInAll.size(), mutants.size(), 100.0 * killedInAll.size() / mutants.size());
			}
		}
	}
}
