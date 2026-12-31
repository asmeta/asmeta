package org.asmeta.flattener.rule;

import java.util.AbstractMap;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import org.apache.log4j.Logger;
import org.asmeta.flattener.statistics.Statistics;
import org.asmeta.parser.AsmetaParserUtility;
import org.asmeta.parser.ParseException;
import org.asmeta.simulator.util.StandardLibrary;
import org.asmeta.simulator.util.StdlFunction;
import org.asmeta.simulator.wrapper.RuleFactory;
import org.asmeta.simulator.wrapper.TermFactory;
import org.eclipse.emf.common.util.EList;

import asmeta.definitions.DefinitionsFactory;
import asmeta.definitions.DefinitionsPackage;
import asmeta.definitions.DerivedFunction;
import asmeta.definitions.Function;
import asmeta.definitions.FunctionFinder;
import asmeta.definitions.InvarConstraint;
import asmeta.definitions.MonitoredFunction;
import asmeta.definitions.RuleDeclaration;
import asmeta.definitions.domains.BasicTd;
import asmeta.definitions.domains.BooleanDomain;
import asmeta.definitions.domains.DomainsFactory;
import asmeta.structure.Asm;
import asmeta.structure.FunctionDefinition;
import asmeta.structure.Signature;
import asmeta.structure.StructureFactory;
import asmeta.terms.TermsFactory;
import asmeta.terms.basicterms.FunctionTerm;
import asmeta.terms.basicterms.LocationTerm;
import asmeta.terms.basicterms.Term;
import asmeta.terms.basicterms.TupleTerm;
import asmeta.terms.basicterms.UndefTerm;
import asmeta.terms.basicterms.VariableTerm;
import asmeta.terms.basicterms.impl.BasictermsFactoryImpl;
import asmeta.terms.furtherterms.ExistsTerm;
import asmeta.terms.furtherterms.ForallTerm;
import asmeta.terms.furtherterms.FurthertermsFactory;
import asmeta.transitionrules.TransitionRulesFactory;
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
//must take into account also the case ifnone (even if there is no ifnone)
//  derived noneforchoose_$d_0 : D
//  derived noneforchoose_$d_0 = forall $d in D with not cond
// 

public class ChooseRuleINVARFlattener extends RuleFlattener {

	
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
			String name = var.getName().replaceAll("\\$", "_X");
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
				logger.debug("guard is false, ifnone present, it is executed");
				newRule = visit(chooseRule.getIfnone());
			}
		} else {
			newRule = visit(chooseRule.getDoRule());
			// translation of the guard
			if (chooseRule.getGuard() != BasictermsFactoryImpl.eINSTANCE.createBooleanTerm(true)) {
				// add the a derived variable for ifnone
				String chooseSomeFoundName = "some_choose_found_" + (chooseCounter -1);
				// if the guard is dynamic, create a derived, otherwsie must be static
				Function chooseExists = ChooseRuleFlattener.createFunctionForTerm(chooseRule.getGuard());
				chooseExists.setName(chooseSomeFoundName);
				chooseExists.setDomain(null);
				BooleanDomain booleanDomain = (BooleanDomain) AsmetaParserUtility.getBasicDomain(DomainsFactory.eINSTANCE,"Boolean");
				chooseExists.setCodomain(booleanDomain);
				chooseExists.setArity(0);
				Signature signature = asm.getHeaderSection().getSignature();
				signature.getFunction().add(chooseExists);
				logger.debug("variable " + chooseSomeFoundName + " added as derived variable");				
				// now add the definition
				// forall $x in D not guard($x)
				ExistsTerm existsChoose = FurthertermsFactory.eINSTANCE.createExistsTerm();
				existsChoose.getVariable().addAll(chooseRule.getVariable());
				existsChoose.getRanges().addAll(chooseRule.getRanges());
				existsChoose.setGuard(chooseRule.getGuard());
				FunctionDefinition def = StructureFactory.eINSTANCE.createFunctionDefinition();
				def.setDefinedFunction(chooseExists);
				def.setBody(existsChoose);
				asm.getBodySection().getFunctionDefinition().add(def);							
				// ADD INVARIANTS if condition is not true
				Term newGuard = trv.visit(chooseRule.getGuard());
				TermsFactory termsPack = TermsFactory.eINSTANCE;
				DefinitionsFactory defPack = DefinitionsFactory.eINSTANCE;
				// implies
				FunctionTerm existsAsTerm = TermsFactory.eINSTANCE.getBasicTerms().createFunctionTerm();
				existsAsTerm.setFunction(chooseExists);
				existsAsTerm.setDomain(booleanDomain);
				// chooseexists implies guard[vars]
				TupleTerm tupleT = AsmetaParserUtility.createPair(existsAsTerm, newGuard, termsPack, defPack, signature);
				Function implies = FunctionFinder.getFunctionByName("implies", asm);
				FunctionTerm invariantTerm = TermsFactory.eINSTANCE.getBasicTerms().createFunctionTerm();
				invariantTerm.setFunction(implies);
				invariantTerm.setArguments(tupleT);
				invariantTerm.setDomain(booleanDomain);
				InvarConstraint invar = DefinitionsFactory.eINSTANCE.createInvarConstraint();
				invar.setBody(invariantTerm);
				asm.getBodySection().getInvariantConstraint().add(invar);
				logger.debug("INV " + newGuard + " is added");
				//translation of the ifnone
				if (chooseRule.getIfnone() == null) {
					logger.debug("ifnone is not present - fine");
				} else {					
					logger.debug("ifnone is present");
					Rule ifNone = visit(chooseRule.getIfnone());
					ConditionalRule cond = TransitionRulesFactory.eINSTANCE.getBasicTransitionRules().createConditionalRule();
					cond.setGuard(existsAsTerm);
					cond.setThenRule(newRule);
					cond.setElseRule(ifNone);
					newRule = cond;
				}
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
		}
		trv.removeMap(map);
		return newRule;
	}

	@Override
	public String getCode() {
		return "ChRI";
	}
}
