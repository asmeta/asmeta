package asmeta.evotest.experiments;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class AnalysisRunnerCoverageIsolationTest extends AnalysisRunnerTestSupport {

	@Test
	void discardedScenarioShouldNotContributeToCoverage() throws Exception {
		var model = model("DiscardedCoverage", "StandardLibrary", """
				signature:
				    monitored trigger: Boolean
				    controlled value: Integer
				definitions:
				    main rule r_Main = if trigger then value := 1 endif
				default init s0:
				    function value = 0
				""");
		var run = suite("coverage", model,
				"set trigger := true;\nstep\ncheck value = 0;",  // Covers the update, then fails.
				"set trigger := false;\nstep\ncheck value = 0;");

		var result = analyze(run);
		assertEquals("OK", result.get("status"));
		assertEquals("1", result.get("n_scenarios"));
		assertEquals("1", result.get("n_failing_scenarios"));
		assertEquals(0.0, Double.parseDouble(result.get("update_rule_coverage")));
	}
}
