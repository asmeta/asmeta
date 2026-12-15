package org.asmeta.atgt.generator;

import static org.junit.Assert.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.List;

import org.apache.log4j.Level;
import org.apache.log4j.Logger;
import org.asmeta.atgt.generator.nusmv.ConverterCounterExample;
import org.asmeta.atgt.generator.nusmv.TestGenerationWithNuSMV;
import org.asmeta.atgt.testoptimizer.UnchangedRemover;
import org.asmeta.atgt.testoptimizer.UnecessaryChangesRemover;
import org.asmeta.flattener.rule.ChooseRuleINVARFlattener;
import org.asmeta.nusmv.main.AsmetaSMV;
import org.asmeta.nusmv.main.AsmetaSMV.ModelCheckerMode;
import org.asmeta.nusmv.util.AsmetaSMVOptions;
import org.asmeta.parser.ASMParser;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import atgt.coverage.AsmCoverageBuilder;
import atgt.coverage.AsmTestSeqContent;
import atgt.coverage.AsmTestSequence;
import atgt.coverage.AsmTestSuite;
import atgt.testseqexport.toAvalla;
import extgt.coverage.combinatorial.StdPairwiseCovBuild;
import tgtlib.definitions.expression.visitors.ExpressionEvaluator;

/**
 * tests for the asmeta generator by using nusmv
 *
 */
public class AsmTestGeneratorTestChoose {
	
	@Test
	public void generateSimpleChoose() throws Exception {
		//Logger.getLogger(TermConverter.class).setLevel(Level.DEBUG);		
		generateFor("examples/simplechoose.asm");
	}

	@Test
	public void generateChoose2() throws Exception {
		//Logger.getLogger(TermConverter.class).setLevel(Level.DEBUG);		
		generateFor(AsmTestGeneratorTest.FILE_BASE + "examples\\simple_example\\Scheduler.asm");
	}

	
	@Test
	public void generateRushHour() throws Exception {
		Logger.getLogger(AsmetaSMV.class).setLevel(Level.DEBUG);
		Logger.getLogger(ChooseRuleINVARFlattener.class).setLevel(Level.DEBUG);
		generateFor(AsmTestGeneratorTest.FILE_BASE +  "examples\\RushHour\\RushHour.asm");
	}

	
	private AsmTestSuite generateFor(String ex) throws IOException, Exception {
		var f = new File(ex);
		assert f.exists() : Paths.get(f.getCanonicalPath()).normalize() + " does not exists";
		asmeta.AsmCollection asms = ASMParser.setUpReadAsm(f);
		// first, convert to SMV - does it work?
		AsmetaSMVOptions.keepNuSMVfile = true;
		AsmetaSMV smvConverter = new AsmetaSMV(f);
		smvConverter.translation();		
		smvConverter.createNuSMVfile();
		//
		// generate the tests
		// USING THE OLD GENERATOR
		//NuSMVASMSpecTestGenerator nuSMVtestGenerator = new NuSMVASMSpecTestGenerator(ex, true);
		//AsmTestSuite result = nuSMVtestGenerator
		//		.generateAbstractTests(Collections.singleton(CriteriaEnum.RULE_GUARD.criteria), 1, ".*");
		// USING THENEW GENERATOR
		NuSMVAsmetaTestGenerator nuSMVtestGenerator = new NuSMVAsmetaTestGenerator(ex, true);
		AsmTestSuite result = nuSMVtestGenerator.generateAbstractTests(5, ".*");
		return result;
	}
}
