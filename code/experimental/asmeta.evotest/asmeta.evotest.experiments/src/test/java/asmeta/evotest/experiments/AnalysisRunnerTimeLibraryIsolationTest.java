package asmeta.evotest.experiments;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class AnalysisRunnerTimeLibraryIsolationTest extends AnalysisRunnerTestSupport {

	@Test
	void analysisShouldUseSameClockForDifferentTimeUnits() throws Exception {
		String clock = """
				signature:
				    static clock: Timer
				    controlled observed: Integer
				definitions:
				    main rule r_Main = observed := currentTime(clock)
				default init s0:
				    function timerUnit($t in Timer) = %s
				    function observed = 0
				""";
		var seconds = model("SecondsClock", "TimeLibrary", clock.formatted("SEC"));
		var milliseconds = model("MillisecondsClock", "TimeLibrary", clock.formatted("MILLISEC"));

		// A 1 ms tick is zero when expressed in seconds.
		var secondsResult = analyze(suite("seconds", seconds, "step\ncheck observed = 0;"));
		assertEquals("OK", secondsResult.get("status"));
		assertEquals("1", secondsResult.get("n_scenarios"));
		assertEquals("0", secondsResult.get("n_failing_scenarios"));

		var millisecondsResult = analyze(suite("milliseconds", milliseconds, "step\ncheck observed = 1;"));
		assertEquals("OK", millisecondsResult.get("status"));
		assertEquals("1", millisecondsResult.get("n_scenarios"));
		assertEquals("0", millisecondsResult.get("n_failing_scenarios"));
	}
}
