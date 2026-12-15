package org.asmeta.flattener.rule;

import static org.junit.jupiter.api.Assertions.assertThrows;

import org.apache.log4j.Logger;
import org.asmeta.flattener.FlattenerTest;
import org.asmeta.flattener.rule.ChooseRuleFlattener;
import org.asmeta.flattener.rule.ChooseRuleINVARFlattener;
import org.junit.Assert;
import org.junit.Before;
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
	
	@Before
	public void setDefaultvalue(){
		ChooseRuleINVARFlattener.addInvariantforNotUndef = true;
		ChooseRuleINVARFlattener.ignoreIfNone = true;
	}

	@Test
	void chooseSimple() throws Exception {
		ChooseRuleINVARFlattener.addInvariantforNotUndef = true;
		String res = flattenerTest("./examples/choose/chooseRuleSimple.asm", true, ChooseRuleINVARFlattener.class);
		Assert.assertTrue(res.contains("INVAR eq(varforchoose__X_i_0,AA)"));
		Assert.assertTrue(res.contains("INVAR neq(varforchoose__X_i_0,undef)"));			    
		ChooseRuleINVARFlattener.addInvariantforNotUndef = false;
		res = flattenerTest("./examples/choose/chooseRuleSimple.asm", true, ChooseRuleINVARFlattener.class);
		Assert.assertTrue(res.contains("INVAR eq(varforchoose__X_i_0,AA)"));
		Assert.assertFalse(res.contains("INVAR neq(varforchoose__X_i_0,undef)"));			    
	}
	@Test
	void chooseSimple2() throws Exception {
		ChooseRuleINVARFlattener.addInvariantforNotUndef = true;
		String res = flattenerTest("./examples/choose/chooseRule.asm", true, ChooseRuleINVARFlattener.class);
	    //INVAR lt(varforchoose__X_a_0,foo(varforchoose__X_a_0))
	    //INVAR neq(varforchoose__X_a_0,undef)
	}

	@Test
	void chooseWithTrue() throws Exception {
		// choose with condition: No invariant is introduced 
		ChooseRuleINVARFlattener.addInvariantforNotUndef = true;
		String res = flattenerTest("./examples/choose/chooseRuleTrue.asm", true, ChooseRuleINVARFlattener.class);
		Assert.assertFalse(res.contains("INVAR eq("));
		Assert.assertTrue(res.contains("INVAR neq(varforchoose__X_a_0,undef)"));			    
		ChooseRuleINVARFlattener.addInvariantforNotUndef = false;
		// not even for undef
		res = flattenerTest("./examples/choose/chooseRuleTrue.asm", true, ChooseRuleINVARFlattener.class);
		Assert.assertFalse(res.contains("INVAR eq("));
		Assert.assertFalse(res.contains("INVAR neq(varforchoose__X_a_0,undef)"));			    
	}

	@Test
	void chooseWithFalse() throws Exception {
		// choose with condition: No invariant is introduced 
		ChooseRuleINVARFlattener.addInvariantforNotUndef = true;
		ChooseRuleINVARFlattener.ignoreIfNone = true;
		String res = flattenerTest("./examples/choose/chooseRuleFalse.asm", true, ChooseRuleINVARFlattener.class);
		System.out.println(res);
		// no invar is added since it is false
		Assert.assertFalse(res.contains("INVAR("));
		ChooseRuleINVARFlattener.ignoreIfNone = false;
		// not even for undef
		res = flattenerTest("./examples/choose/chooseRuleFalse.asm", true, ChooseRuleINVARFlattener.class);
		Assert.assertFalse(res.contains("INVAR("));
	}

	
	
	
	@Test
	void chooseWithTrueandIfNone() throws Exception {
		// choose with condition: No invariant is introduced 
		ChooseRuleINVARFlattener.addInvariantforNotUndef = true;
		String res = flattenerTest("./examples/choose/chooseRuleTrueIfNone.asm", true, ChooseRuleINVARFlattener.class);
		Assert.assertFalse(res.contains("INVAR eq("));
		Assert.assertTrue(res.contains("INVAR neq(varforchoose__X_a_0,undef)"));			    
		ChooseRuleINVARFlattener.addInvariantforNotUndef = false;
		// not even for undef
		res = flattenerTest("./examples/choose/chooseRuleTrueIfNone.asm", true, ChooseRuleINVARFlattener.class);
		Assert.assertFalse(res.contains("INVAR eq("));
		Assert.assertFalse(res.contains("INVAR neq(varforchoose__X_a_0,undef)"));			    
		ChooseRuleINVARFlattener.ignoreIfNone = false;
		try{
			res = flattenerTest("./examples/choose/chooseRuleTrueIfNone.asm", true, ChooseRuleINVARFlattener.class);
		} catch (Exception e) {
			assert e instanceof UnsupportedOperationException;
			Assert.assertTrue(e.getMessage().contains("ifnone is not supported yet"));
		}
	}

	
	
	@Test
	void chooseWithIfNone() throws Exception {
		ChooseRuleINVARFlattener.ignoreIfNone = false;
		try{
			String res = flattenerTest("./examples/choose/chooseRuleIfNone.asm", true, ChooseRuleINVARFlattener.class);
		} catch (Exception e) {
			assert e instanceof UnsupportedOperationException;
			Assert.assertTrue(e.getMessage().contains("ifnone is not supported yet"));
		}
		ChooseRuleINVARFlattener.ignoreIfNone = true;
		String res = flattenerTest("./examples/choose/chooseRuleIfNone.asm", true, ChooseRuleINVARFlattener.class);
		System.out.println(res);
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
