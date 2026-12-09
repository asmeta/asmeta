package org.asmeta.flattener.rule;

import static org.junit.jupiter.api.Assertions.assertThrows;

import org.apache.log4j.Logger;
import org.asmeta.flattener.FlattenerTest;
import org.asmeta.flattener.rule.ChooseRuleFlattener;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

class ChooseRuleCondFlattenerTest extends FlattenerTest {
	
	@BeforeAll
	static void init() {
		Logger.getRootLogger().removeAllAppenders();
		Logger.getRootLogger().addAppender(new org.apache.log4j.ConsoleAppender(new org.apache.log4j.SimpleLayout()));
		Logger.getLogger(ChooseRuleCondFlattener.class).setLevel(org.apache.log4j.Level.DEBUG);
	}
	
	@AfterAll
	static void reset() {
		Logger.getRootLogger().removeAllAppenders();
	}
	

	@Test
	void choose() throws Exception {
		String res = flattenerTest("./examples/chooseRuleSimple.asm", true, ChooseRuleCondFlattener.class);
		System.out.println(res);
		
	}

	// This test is disabled because the current implementation of ChooseRuleINVARFlattener does not handle the case where none of the conditions are satisfied.
	@Test @Disabled
	void chooseWithNone() throws Exception {
		flattenerTest("./examples/chooseRuleIfNone.asm", true, ChooseRuleCondFlattener.class);
	}

	@Test
	void forallChoose() throws Exception {
		assertThrows(AssertionError.class, () ->
			flattenerTest("./examples/forallChooseRule.asm", true, ChooseRuleCondFlattener.class));
	}
	@Test
	void forallChoose2() throws Exception {	
		flattenerTest("../../../../asm_examples/examples/SemaforiAttraversamentoPedonale.asm", true, ChooseRuleCondFlattener.class);
	}

}
