package org.asmeta.flattener.rule;

import java.util.AbstractMap;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import org.apache.log4j.Logger;
import org.asmeta.flattener.statistics.Statistics;
import org.eclipse.emf.common.util.EList;

import asmeta.definitions.DefinitionsFactory;
import asmeta.definitions.DefinitionsPackage;
import asmeta.definitions.InvarConstraint;
import asmeta.definitions.MonitoredFunction;
import asmeta.definitions.RuleDeclaration;
import asmeta.structure.Asm;
import asmeta.structure.Signature;
import asmeta.terms.basicterms.LocationTerm;
import asmeta.terms.basicterms.Term;
import asmeta.terms.basicterms.VariableTerm;
import asmeta.terms.basicterms.impl.BasictermsFactoryImpl;
import asmeta.transitionrules.basictransitionrules.ChooseRule;
import asmeta.transitionrules.basictransitionrules.ConditionalRule;
import asmeta.transitionrules.basictransitionrules.Rule;

//
// transform a choose rule in a standard rule with the element as monitored with a conditional instead of a choose
// 
// choose $x in D with cond($x) do R[$x] 
//  becomes
// varforchoose_$x_0 : D monitored
// if cond(varforchoose_$x_0) then R[varforchoose_$x_0/$x] else skip
//
// IT IS WRONG !!!!  angelo 12/2026 
// 
public class ChooseRuleCondFlattener extends RuleFlattener {

	public static final String CODE = "ChRC";

	static Logger logger = Logger.getLogger(ChooseRuleCondFlattener.class);

	private int chooseCounter = 0;
	// keep track of the variables --> original choosen var and its rule
	private Map<String, AbstractMap.SimpleEntry<String, RuleDeclaration>> varsConvertedToMon = new HashMap<>();

	static public Map<String, AbstractMap.SimpleEntry<String, RuleDeclaration>> lastChooseVars;

	public ChooseRuleCondFlattener(Asm asm) {
		super(asm);
		logger.debug("flattener ChooseRuleCondFlattener created for ASM " + asm.getName());
	}

	@Override
	public Asm flattenASM() {
		logger.debug("flattening ChooseRuleCondFlattener ASM " + asm.getName());
		Asm result = super.flattenASM();
		// copy
		lastChooseVars = Collections.unmodifiableMap(varsConvertedToMon);
		return result;
	}

	@Override
	public Rule visit(ChooseRule chooseRule) {
		logger.debug("chooseRule is being flattened");
		// Statistics.getInstance().increaseValue(this.getClass().getName());
		Statistics.getInstance().increaseValue(this.getCode());
		//
		EList<VariableTerm> vars = chooseRule.getVariable();
		// the mapping of the choose variable to the new monitored variable
		Map<VariableTerm, Term> map = new HashMap<>();
		// transform every variable in a monitored variable and add it to the signature
		for (VariableTerm var : vars) {
			logger.debug("choose variable " + var.getName() + " of domain " + var.getDomain());
			// 1. create a new monitored variable
			// value and domain of choose variable
			// add as monitored function
			MonitoredFunction chosenVar = DefinitionsPackage.eINSTANCE.getDefinitionsFactory()
					.createMonitoredFunction();
			chosenVar.setArity(0);
			// varName = "var_" + var.getName() + "_" + chooseCounter;
			String name = var.getName().replaceAll("\\$", "_X_");
			String chosenVarName = "varforchoose_" + name + "_" + chooseCounter++;
			chosenVar.setName(chosenVarName);
			// it is a variable, use the codomain
			chosenVar.setDomain(null);
			chosenVar.setCodomain(var.getDomain());
			chosenVar.setArity(0);
			// add to the map, so
			assert !varsConvertedToMon.containsKey(chosenVarName)
					: chosenVarName + " already taken in rule declaration " + varsConvertedToMon.get(chosenVarName);
			varsConvertedToMon.put(chosenVarName, new AbstractMap.SimpleEntry<>(var.getName(), currentRuleDeclaration));
			// add chosen var to the signature
			Signature signature = asm.getHeaderSection().getSignature();
			signature.getFunction().add(chosenVar);
			logger.debug("variable " + chosenVar + " added as monitor variable");
			//
			// rewrite the internal rule by substituing the variable
			// replace variable in the rest of the rule
			LocationTerm lt = ruleFact.createLocationTerm();
			lt.setFunction(chosenVar);
			lt.setDomain(chosenVar.getDomain());
			// add the new assignment for the variale
			map.put(var, lt);
		}
		// build the new conditional rule with the guard of the choose rule
		// the guard is FALSE
		if (chooseRule.getGuard() == BasictermsFactoryImpl.eINSTANCE.createBooleanTerm(false)) {
			// if guard is false, then the choose rule is not executed, so we can return skip
			if (chooseRule.getIfnone() != null) {
				// if there is an ifnone, we need to execute it
				Rule newIfNoneRule = visit(chooseRule.getIfnone());
				return newIfNoneRule;
			} else {
				// if there is no ifnone, we can return skip
				logger.debug("guard is false, returning skip");
				return ruleFact.createSkipRule();
			}
		} else if (chooseRule.getGuard() == BasictermsFactoryImpl.eINSTANCE.createBooleanTerm(true)) {
			// build the new do_rule
			Rule newRule = visit(chooseRule.getDoRule());
			// if guard is true, then we can return the new rule directly
			logger.debug("guard is true, returning new rule");
			return newRule;
		} else {
			// if guard is not true or false, then we need to create a conditional rule
			logger.debug("guard is not true or false, creating conditional rule");
			trv.addMap(map);
			Term newGuard = trv.visit(chooseRule.getGuard());
			ConditionalRule newCondRule = ruleFact.createConditionalRule();
			Rule newRule = visit(chooseRule.getDoRule());
			newCondRule.setGuard(newGuard);
			newCondRule.setThenRule(newRule);
			// no ifnone
			if (chooseRule.getIfnone() != null) { 
				Rule newIfNoneRule = visit(chooseRule.getIfnone());
				newCondRule.setElseRule(newIfNoneRule);				
			}
			trv.removeMap(map);
			return newCondRule;
		}
	}

	@Override
	public String getCode() {
		return CODE;
	}
}
