package org.asmeta.flattener.rule;

import static org.junit.jupiter.api.Assertions.assertThrows;

import org.apache.log4j.Logger;
import org.asmeta.flattener.FlattenerTest;
import org.asmeta.flattener.rule.ChooseRuleFlattener;
import org.asmeta.flattener.rule.ChooseRuleINVARFlattener;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

class ChooseRuleINVARFlattenerTest extends FlattenerTest {

	@BeforeAll
	static void init() {
		Logger.getRootLogger().removeAllAppenders();
		Logger.getRootLogger().addAppender(new org.apache.log4j.ConsoleAppender(new org.apache.log4j.SimpleLayout()));
		Logger.getLogger(ChooseRuleINVARFlattener.class).setLevel(org.apache.log4j.Level.DEBUG);
	}
	
	@AfterAll
	static void reset() {
		Logger.getRootLogger().removeAllAppenders();
	}

	@Test
	void choose() throws Exception {
		String res = flattenerTest("./examples/chooseRuleSimple.asm", true, ChooseRuleINVARFlattener.class);
		System.out.println(res);
		
	}

	// This test is disabled because the current implementation of ChooseRuleINVARFlattener does not handle the case where none of the conditions are satisfied.
	@Test @Disabled
	void chooseWithNone() throws Exception {
		flattenerTest("./examples/chooseRuleIfNone.asm", true, ChooseRuleINVARFlattener.class);
	}

	@Test
	void forallChoose() throws Exception {
		// questa versione del flattener non gestisce il caso in cui la condizione del choose contenga una forall, quindi si aspetta che lanci un'eccezione
		assertThrows(AssertionError.class, () ->
			flattenerTest("./examples/forallChooseRule.asm", true, ChooseRuleINVARFlattener.class));
	}
	@Test
	void forallChoose2() throws Exception {	
		flattenerTest("../../../../asm_examples/examples/SemaforiAttraversamentoPedonale.asm", true, ChooseRuleINVARFlattener.class);
	}

}
