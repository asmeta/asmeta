package asmeta.evotest.experiments.utils;

import java.time.temporal.ChronoUnit;

import org.asmeta.simulator.Environment;
import org.asmeta.simulator.Environment.TimeMngt;

/**
 * Fixed clock convention for experiments that execute the simulator (both in scenario generation and validation).
 *
 */
public final class ExperimentalTime {

	private ExperimentalTime() {
	}

	public static void configure() {
		Environment.timeMngt = TimeMngt.auto_increment;
		Environment.currentTimeUnit = ChronoUnit.MILLIS;
		Environment.auto_increment_delta = 1;
	}
}
