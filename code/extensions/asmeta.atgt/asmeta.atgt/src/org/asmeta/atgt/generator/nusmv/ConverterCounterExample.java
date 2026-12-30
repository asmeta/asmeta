package org.asmeta.atgt.generator.nusmv;

import java.util.Collections;
import java.util.AbstractMap.SimpleEntry;

import javax.management.RuntimeErrorException;

import org.apache.log4j.Logger;
import org.asmeta.flattener.rule.ChooseRuleINVARFlattener;

import asmeta.definitions.RuleDeclaration;
import atgt.coverage.AsmTestCondition;
import atgt.coverage.AsmTestSeqContent;
import atgt.coverage.AsmTestSequence;
import atgt.specification.ASMSpecification;
import atgt.specification.type.AbstractType;
import tgtlib.definitions.expression.FunctionTerm;
import tgtlib.definitions.expression.IdExpression;
import tgtlib.definitions.expression.type.EnumConstCreator;
import tgtlib.definitions.expression.type.EnumType;
import tgtlib.definitions.expression.type.EnumerableType;
import tgtlib.definitions.expression.type.IntegerType;
import tgtlib.definitions.expression.type.Type;
import tgtlib.specification.Specification;
import tgtlib.specification.location.Constant;
import tgtlib.specification.location.DerivedFunction;
import tgtlib.specification.location.Function;
import tgtlib.specification.location.Location;
import tgtlib.specification.location.AsmVariable;

/**
 * convert a counter example of the model checker to a test sequence
 */
public class ConverterCounterExample {

	private static final EnumConstCreator ENUM_CONST_CREATOR = new EnumConstCreator();

	public static boolean IncludeUnchangedVariables = false;

	private final static Logger LOG = Logger.getLogger(ConverterCounterExample.class);

	public static AsmTestSequence convert(Counterexample test, Specification spec, AsmTestCondition tc) {
		return convert(test, spec, tc, IncludeUnchangedVariables);
	}
//	static List<IdExpression> functions = new ArrayList<>();

	public static AsmTestSequence convert(Counterexample test, Specification spec, AsmTestCondition tc,
			boolean includeUnchangedVariables) {
		//
		LOG.debug("converting cex with " + test.length() + " states to ASM test");
		//
		AsmTestSeqContent.addOnlyChangeValues = !includeUnchangedVariables;
		AsmTestSequence asmTestSequence = new AsmTestSequence(tc);
		for (ModelCheckerState mcs : test) {
			asmTestSequence.addState();
			for (String var : mcs.getVars()) {
				// System.out.println(var);
				// value
				String val = mcs.getVarValue(var);
				assert val != null;
				String locationName = var.replaceAll("\\(", "\\[").replaceAll("\\)", "\\]");
				// case 1: a variable
				// if it is a variable
				AsmVariable v = spec.getVariable(locationName);
				if (v != null) {
					asmTestSequence.addAssignment(v, val);
					continue;
				}
				// case 2 a function
				// it can be a function
				if (var.contains("_")) {
					String funName = var.substring(0, var.indexOf('_'));
					if (spec.getFunction(funName) != null) {
						// cannot be a function
						assert !funName.contains("(");
						asmTestSequence.addAssignment(var, val, Location.VarKind.CONTROLLED);
						continue;
					}
				}
				if (var.contains("(")) {
					String funName = var.substring(0, var.indexOf('('));
					Function function = spec.getFunction(funName);
//					IdExpression id = function.getIdExpression();
//					System.err.println(id.getIdString() + " " + System.identityHashCode(id));
//					functions.add(id);
//					System.out.println(functions);
//					functions.stream().forEach(x -> System.out.println(x.hashCode()));
//					functions.stream().forEach(x -> System.out.println(System.identityHashCode(x)));
//					functions.stream().forEach(x -> System.out.println(System.identityHashCode(x.getType())));
					if (function != null) {
						FunctionTerm ft = ConverterCounterExample.extractFunctionTerm(var, spec);
						assert ft.getFunction() == function.getIdExpression();
						// TODO let asmtest sequence accept also function
						asmTestSequence.addAssignment(ft, val, function.getVarKind());
						continue;
					}
					throw new RuntimeException("with ( but not a function???");
				}
				// derived function
				DerivedFunction dv = spec.getDerivedFunction(var);
				if (dv != null) {
					// add as controlled (useful to link)
					asmTestSequence.addAssignment(var, val, Location.VarKind.CONTROLLED);
					continue;
				}
				// static functions,
				Constant constant = spec.getConstantByName(var);
				if (constant != null) {
					// add as controlled - so to be checked
					asmTestSequence.addAssignment(var, val, Location.VarKind.CONTROLLED);
					continue;
				}
				// skip choose variables
				// these are still create with this name if flattener is not applied
				if (var.contains("$")) {
					System.err.println("skipping variable - created for choose " + var);
					continue;
				}
				
				LOG.error("variable " + var + " assigned to " + val + " not found");
				LOG.error(spec.getVariables());
				LOG.error(ChooseRuleINVARFlattener.lastChooseVars);
				throw new RuntimeException();
			}
		}
		return asmTestSequence;
	}

	/**
	 * given a location of tuple foo(kkk) build the funtionTerm (subtype of
	 * Expression for ATGT)
	 *
	 * @param location
	 * @return
	 */
	private static FunctionTerm extractFunctionTerm(String location, Specification spec) {
		String functionName = location.substring(0, location.indexOf("("));
		Function f = spec.getFunction(functionName);
		assert f != null;
		String argument = location.substring(location.indexOf("(") + 1, location.length() - 1);
		// only one argument allowed
		assert !argument.contains(",");
		IdExpression argId = null;
		// all the types (like boolean and so on)
		Type domain = f.getDomain();
		if (domain instanceof EnumerableType et) {
			if (et instanceof EnumType) {
				argId = ((EnumType) et).getEnumConst(argument);
			} else {
				argId = ENUM_CONST_CREATOR.createIdExpression(argument, IntegerType.INTEGER_TYPE);
			}
			assert argId != null : argument + " not found in " + et;
			FunctionTerm ft = new FunctionTerm(f.getIdExpression(), f.getCodomain(), Collections.singletonList(argId));
			return ft;
		} else if (domain instanceof AbstractType) {
			argId = ENUM_CONST_CREATOR.createIdExpression(argument,domain);
			FunctionTerm ft = new FunctionTerm(f.getIdExpression(), f.getCodomain(), Collections.singletonList(argId));
			return ft;
		}
		throw new RuntimeException("location "+ location + "type " + domain + " is not enum");
	}
}