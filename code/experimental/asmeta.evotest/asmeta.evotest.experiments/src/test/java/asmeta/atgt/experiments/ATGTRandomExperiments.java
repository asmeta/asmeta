package asmeta.atgt.experiments;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.util.List;
import java.util.Map;

import org.apache.log4j.Level;
import org.apache.log4j.Logger;
import org.asmeta.atgt.rndgenerator.AsmTestGeneratorBySimulation;
import org.asmeta.parser.ASMParser;
import org.asmeta.xt.validator.AsmetaV;
import org.asmeta.xt.validator.RuleEvalWCov;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import asmeta.AsmCollection;
import atgt.coverage.AsmTestSequence;
import atgt.coverage.AsmTestSuite;
import atgt.testseqexport.toAvalla;

// vorrei scrivere un test che generi un test random e lo salvi in avalla, poi lo validi con asmetaV
public class ATGTRandomExperiments {
		
		@ParameterizedTest
		@CsvSource({ "false, false", // generation and validation taking the first --> no failure
					 "false, true", // flacky test 
					 "true, true", // use pick which is correctly read by the validator --> no failure
					 "true, false" // use pick which is correctly read by the validator --> no failure
					 })
		public void testRandom(boolean shufflegen,boolean shuffleVal) throws Exception {
			Logger.getLogger("org.asmeta.simulator.main.Simulator").setLevel(Level.OFF);
			//String asmPath ="../../../extensions/asmeta.atgt/asmeta.atgt.test/examples/simplechoose.asm";
			//String asmPath ="../../../extensions/asmeta.atgt/asmeta.atgt.test/examples/simplechooseBiGDomain.asm";
			String asmPath ="../../../extensions/asmeta.atgt/asmeta.atgt.test/examples/simplechooseInt.asm";
			// get the ASMETA spec
			AsmCollection asm = ASMParser.setUpReadAsm(new File(asmPath));
			// generate the test - only 1 test
			AsmTestGeneratorBySimulation randomTestGenerator = new AsmTestGeneratorBySimulation(asm, 5, 1);
			AsmTestSuite tests = randomTestGenerator.getTestSuite(shufflegen);
			//
			for (AsmTestSequence test: tests) {
				// save to avalla
				// save avalla
				String scenarioName = "scenarios/scenario_rnd_"+ asm.getMain().getName() + "_" +(shufflegen ? "shuffle" : "deterministic") +".avalla";
				toAvalla exporter = new toAvalla(new File(scenarioName), test, new File(asmPath).toString());
				exporter.saveToStream();
				// call the validator
				List<String> results = AsmetaV.execValidation(scenarioName,	AsmetaV.computeCoverage, shuffleVal).failedScenarios;
				System.err.println("results: " + results);
				RuleEvalWCov.reset();
				
			}
		}
		
		
		
	
	

}
