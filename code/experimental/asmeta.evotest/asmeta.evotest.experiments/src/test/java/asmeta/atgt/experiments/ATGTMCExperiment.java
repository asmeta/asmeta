package asmeta.atgt.experiments;

import java.io.File;
import java.util.List;

import org.asmeta.atgt.generator.NuSMVAsmetaTestGenerator;
import org.asmeta.parser.ASMParser;
import org.asmeta.xt.validator.AsmetaV;
import org.asmeta.xt.validator.RuleEvalWCov;
import org.junit.jupiter.api.Test;

import asmeta.AsmCollection;
import atgt.coverage.AsmTestSequence;
import atgt.coverage.AsmTestSuite;
import atgt.testseqexport.toAvalla;

// this is generate by sing the model checker
public class ATGTMCExperiment {

	@Test
	public void testATGT() throws Exception {
		// String asmPath
		// ="../../../extensions/asmeta.atgt/asmeta.atgt.test/examples/simplechoose.asm";
		//String asmPath = "../../../extensions/asmeta.atgt/asmeta.atgt.test/examples/simplechooseBiGDomain.asm";
		String asmPath = "../../../extensions/asmeta.atgt/asmeta.atgt.test/examples/simplechooseInt.asm";
		// get the ASMETA spec
		AsmCollection asm = ASMParser.setUpReadAsm(new File(asmPath));
		// generate the test
		NuSMVAsmetaTestGenerator testGenerator = new NuSMVAsmetaTestGenerator(asmPath, false);
		// with 1 works
		//AsmTestSuite tests = testGenerator.generateAbstractTests(5, ".*");
		// with 5 it does not 
		AsmTestSuite tests = testGenerator.generateAbstractTests(1, "T2");
		// 
		for (AsmTestSequence test : tests) {
			String tpname = test.getGeneratedFor().toString().substring(0,2);
			// save avalla
			String scenarioName = "scenarios/scenario_nusmv_" + asm.getMain().getName() + "_" + tpname + ".avalla";
			toAvalla exporter = new toAvalla(new File(scenarioName), test, new File(asmPath).toString());
			exporter.saveToStream();
			// call the validator
			List<String> results = AsmetaV.execValidation(scenarioName, AsmetaV.computeCoverage, true);
			System.out.println("results: " + results);
			RuleEvalWCov.reset();

		}
	}

}
