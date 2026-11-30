package asmeta.evotest.experiments;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.RepeatedTest;

class AnalysisRunnerMutationReproducibilityTest extends AnalysisRunnerTestSupport {

	@RepeatedTest(value = 20, failureThreshold = 1)
	void analysisShouldReproduceChooseMutants() throws Exception {
		var model = model("TwoChoices", "StandardLibrary", """
				signature:
				    enum domain Side = {LEFT | RIGHT}
				    controlled chosen: Side
				definitions:
				    main rule r_Main =
				        choose $s in Side with true do chosen := $s
				""");

		var result = analyze(suite("mutation", model, "step\ncheck chosen = LEFT;"));
		assertEquals("OK", result.get("status"));
		assertEquals("1", result.get("chooserulemutator_count"));
		// Seed 42 selects RIGHT, so this mutant is always killed.
		assertEquals("1", result.get("chooserulemutator_killed"));
	}
}
