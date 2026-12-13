package org.asmeta.nusmv.main;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.stream.Stream;

import org.asmeta.flattener.rule.ChooseRuleINVARFlattener;
import org.junit.jupiter.api.Test;

public class AsmetaSMVChoose extends AsmetaSMVtestTranslateBase {

	//
	
	@Test
	public void testGuardTRUE() {
		// with the guard true the invariant is not generated
		ChooseRuleINVARFlattener.addInvariantforNotUndef = false;
		assertTrue(testOneSpec("examples/chooseProblem2.asm"));
		assertFalse(contains("examples/chooseProblem2.smv", "INVAR"));
		// with the guard true the invariant is generated if the option is set to true
		ChooseRuleINVARFlattener.addInvariantforNotUndef = true;
		assertTrue(testOneSpec("examples/chooseProblem2.asm"));
		assertTrue(contains("examples/chooseProblem2.smv", "INVAR"));
	}

	@Test
	public void testBarberShop() {
		// with the guard true the invariant is not generated
		ChooseRuleINVARFlattener.addInvariantforNotUndef = true;
		ChooseRuleINVARFlattener.ignoreIfNone = true;
		assertTrue(testOneSpec(ASMETA_EXAMPLES + "examples\\sleepingBarber\\sleepingBarber.asm"));
	}

	
	
	private boolean contains(String fileName, CharSequence stringToSearch) {
		try (Stream<String> stream = Files.lines(Paths.get(fileName))) {
			// search all
			long count = stream.filter(l -> l.contains(stringToSearch)).count();
			return count > 0;
			// do whatever
		} catch (IOException e) {
			// log exception
			throw new RuntimeException();
		}
	}

}
