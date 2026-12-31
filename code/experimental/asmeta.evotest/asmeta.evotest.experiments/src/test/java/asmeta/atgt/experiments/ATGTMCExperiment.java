package asmeta.atgt.experiments;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.FileNotFoundException;
import java.util.List;

import org.apache.log4j.Level;
import org.apache.log4j.Logger;
import org.asmeta.atgt.coverage.AsmetaAsSpec;
import org.asmeta.atgt.generator.AsmTestGenerator;
import org.asmeta.atgt.generator.NuSMVAsmetaTestGenerator;
import org.asmeta.atgt.generator.NuSMVTestGenerator;
import org.asmeta.atgt.generator.nusmv.ConverterCounterExample;
import org.asmeta.flattener.rule.ChooseRuleINVARFlattener;
import org.asmeta.parser.ASMParser;
import org.asmeta.xt.validator.AsmetaV;
import org.asmeta.xt.validator.RuleEvalWCov;
import org.asmeta.xt.validator.ValidationResults;
import org.junit.jupiter.api.Test;

import asmeta.AsmCollection;
import atgt.coverage.AsmTestSequence;
import atgt.coverage.AsmTestSuite;
import atgt.testseqexport.toAvalla;

// this is generate by sing the model checker
public class ATGTMCExperiment {

	@Test
	public void testATGT() throws Exception {
		Logger.getLogger(NuSMVTestGenerator.class).setLevel(Level.DEBUG);
		Logger.getLogger(ChooseRuleINVARFlattener.class).setLevel(Level.DEBUG);
		Logger.getLogger("org.asmeta.parser").setLevel(Level.OFF);
		Logger.getLogger(AsmetaAsSpec.class).setLevel(Level.DEBUG);
		Logger.getLogger(AsmTestGenerator.class).setLevel(Level.DEBUG);
		Logger.getLogger(ConverterCounterExample.class).setLevel(Level.DEBUG);
		//String asmPath ="../../../extensions/asmeta.atgt/asmeta.atgt.test/examples/simplechoose.asm";
		//String asmPath = "../../../extensions/asmeta.atgt/asmeta.atgt.test/examples/simplechooseBiGDomain.asm";
		//String asmPath = "../../../extensions/asmeta.atgt/asmeta.atgt.test/examples/simplechooseInt.asm";
		String asmPath = "../../../extensions/asmeta.atgt/asmeta.atgt.test/examples/simplechoose_f4.asm";
		//String asmPath = "../../../extensions/asmeta.atgt/asmeta.atgt.test/examples/simplechoose_f5.asm";
		generateTests(asmPath);
//		// call the validator for all the scenario
//		ValidationResults execValidation = AsmetaV.execValidation( "scenarios/nusmv/", AsmetaV.computeCoverage, true);
//		List<String> results = execValidation.failedScenarios;
//		assertTrue(results.isEmpty(), "failed " + results);
//		System.out.println(execValidation.getCSVLines("simple"));
//		System.out.println("mutation score: " + results);		
	}

	private void generateTests(String asmPath) throws Exception, FileNotFoundException {
		// get the ASMETA spec
		AsmCollection asm = ASMParser.setUpReadAsm(new File(asmPath));
		// generate the test
		NuSMVAsmetaTestGenerator testGenerator = new NuSMVAsmetaTestGenerator(asmPath, false);
		// of now it works
		AsmTestSuite tests = testGenerator.generateAbstractTests(5, ".*");
		// with 1 it does not 
		//AsmTestSuite tests = testGenerator.generateAbstractTests(5, "T2");
		// 
		for (AsmTestSequence test : tests) {
			System.out.println("test " + test.getName() + "[" + test.numberOfStates()+ "]");
			String tpname = test.getGeneratedFor().getName().replaceAll("[^a-zA-Z0-9]", "_");
			// save avalla
			String scenarioName = "scenarios/nusmv/scenario_nusmv_" + asm.getMain().getName() + "_" + tpname + ".avalla";
			toAvalla exporter = new toAvalla(new File(scenarioName), test, new File(asmPath).toString());
			exporter.saveToStream();
//			List<String> results = AsmetaV.execValidation(scenarioName, AsmetaV.computeCoverage, true).failedScenarios;
//			System.out.println("results: " + results);
//			RuleEvalWCov.reset();
		}
	}

}
