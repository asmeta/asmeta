package org.asmeta.flattener.rule;

import java.util.AbstractMap;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import org.apache.log4j.Logger;
import org.asmeta.flattener.statistics.Statistics;
import org.asmeta.simulator.util.StdlFunction;
import org.asmeta.simulator.wrapper.TermFactory;
import org.eclipse.emf.common.util.EList;

import asmeta.definitions.DefinitionsFactory;
import asmeta.definitions.DefinitionsPackage;
import asmeta.definitions.InvarConstraint;
import asmeta.definitions.MonitoredFunction;
import asmeta.definitions.RuleDeclaration;
import asmeta.structure.Asm;
import asmeta.structure.Signature;
import asmeta.terms.TermsFactory;
import asmeta.terms.basicterms.LocationTerm;
import asmeta.terms.basicterms.Term;
import asmeta.terms.basicterms.UndefTerm;
import asmeta.terms.basicterms.VariableTerm;
import asmeta.terms.basicterms.impl.BasictermsFactoryImpl;
import asmeta.transitionrules.basictransitionrules.ChooseRule;
import asmeta.transitionrules.basictransitionrules.ConditionalRule;
import asmeta.transitionrules.basictransitionrules.Rule;

//
// transform a choose rule in a standard rule with the element as monitored with some constraints given in INVAR
// for example
//  choose $d in D with cond do R[$d]
// becomes
//  monitored varforchoose_$d_0 : D 
//  R[$d/varforchoose_$d_0] 
// and add the invariant
// INVAR cond(varforchoose_$d_0)
//
public class ChooseRuleINVARFlattener extends RuleFlattener {

	// if there is ifnone, ignore - not sure how to translate the ifnone
	// it does not preserve the semantics
	public static boolean ignoreIfNone = true;

	// if true then add the invrant stating that the variable choose cannot be undef
	static public boolean addInvariantforNotUndef = true;

	static Logger logger = Logger.getLogger(ChooseRuleINVARFlattener.class);

	private int chooseCounter = 0;
	// keep track of the variables --> original choosen var and its rule
	private Map<String, AbstractMap.SimpleEntry<String, RuleDeclaration>> varsConvertedToMon = new HashMap<>();

	static public Map<String, AbstractMap.SimpleEntry<String, RuleDeclaration>> lastChooseVars;

	public ChooseRuleINVARFlattener(Asm asm) {
		super(asm);
		logger.debug("flattener ChooseRuleINVARFlattener created for ASM " + asm.getName());
	}

	@Override
	public Asm flattenASM() {
		logger.debug("flattening ChooseRuleINVARFlattener ASM " + asm.getName());
		Asm result = super.flattenASM();
		// copy
		lastChooseVars = Collections.unmodifiableMap(varsConvertedToMon);
		return result;
	}

	@Override
	public Rule visit(ChooseRule chooseRule) {
		logger.debug("chooseRule  is being flattened");
		// Statistics.getInstance().increaseValue(this.getClass().getName());
		Statistics.getInstance().increaseValue(this.getCode());
		// keep track of the variables and their new monitored variable
		Map<VariableTerm, Term> map = new HashMap<>();
		//
		EList<VariableTerm> vars = chooseRule.getVariable();
		for (VariableTerm var : vars) {
			logger.debug("choose variable " + var);
			// 1. create a new monitored variable
			// add as monitored function
			MonitoredFunction chosenVar = DefinitionsPackage.eINSTANCE.getDefinitionsFactory()
					.createMonitoredFunction();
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
		// add the map to the transition rule visitor, so that it can be used in the
		// visit of the do rule
		trv.addMap(map);
		// build the new do rule
		Rule newRule = null;
		// first case: never fires sine is it false
		if (chooseRule.getGuard() == BasictermsFactoryImpl.eINSTANCE.createBooleanTerm(false)) {			
			if (chooseRule.getIfnone() == null) {
				logger.debug("guard is false, skip rule is added");
				newRule = ruleFact.createSkipRule();
			} else {
				logger.debug("guard is false, if non present, it is executed");
				newRule = visit(chooseRule.getIfnone());
			}
		} else {
			newRule = visit(chooseRule.getDoRule());
			// traslation of the guard
			if (chooseRule.getGuard() != BasictermsFactoryImpl.eINSTANCE.createBooleanTerm(true)) {
					// ADD INVARIANTS if condition is not true
					InvarConstraint invar = DefinitionsFactory.eINSTANCE.createInvarConstraint();
					Term newGuard = trv.visit(chooseRule.getGuard());
					invar.setBody(newGuard);
					asm.getBodySection().getInvariantConstraint().add(invar);
					logger.debug("INV " + newGuard + " is added");
			} else{
				logger.debug("guard true - no need to have invariants INVAR for the variable related to the guard");
			}
			// if required, add the iINV for undef 
			if (addInvariantforNotUndef) {
				StdlFunction stdlFunc = new StdlFunction(asm);
				UndefTerm undefTerm = TermsFactory.eINSTANCE.getBasicTerms().createUndefTerm();
				for (VariableTerm var : vars) {
					// add also the invariant for not undef
					InvarConstraint invarNotUndef = DefinitionsFactory.eINSTANCE.createInvarConstraint();
					Term notUndef = stdlFunc.neq(map.get(var), undefTerm);
					invarNotUndef.setBody(notUndef);
					asm.getBodySection().getInvariantConstraint().add(invarNotUndef);
					logger.debug("INV " + notUndef + " is added");
				}
			} else {
				logger.debug("no INV for not undef is added");
			}

			//translation of the ifnon
			if (ignoreIfNone || chooseRule.getIfnone() == null) {
				if (ignoreIfNone) {
					logger.debug("ifnone is ignored, the ifnone rule is not translated");
				} else {
					logger.debug("ifnone is not present");
				}
			} else {
				logger.debug("ifnone is not ignored and it is present, the ifnone rule is added");
				// TODO
				// Rule newIfNoneRule = visit(chooseRule.getIfnone());
				// newCondRule.setElseRule(newIfNoneRule);
				throw new UnsupportedOperationException("ifnone is not supported yet");
			}
		}
		trv.removeMap(map);
		return newRule;
	}

	@Override
	public String getCode() {
		return "ChRI";
	}
}
