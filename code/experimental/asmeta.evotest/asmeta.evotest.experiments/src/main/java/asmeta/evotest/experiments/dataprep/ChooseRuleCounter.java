package asmeta.evotest.experiments.dataprep;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import org.asmeta.avallaxt.validation.RuleExtractorFromMacroDecl;
import org.asmeta.parser.ASMParser;
import org.asmeta.parser.util.AsmPrinter;
import org.asmeta.parser.util.ImportFlattener;
import org.eclipse.emf.common.util.EList;

import asmeta.AsmCollection;
import asmeta.definitions.RuleDeclaration;
import asmeta.structure.Asm;
import asmeta.transitionrules.basictransitionrules.ChooseRule;
import asmeta.transitionrules.basictransitionrules.MacroDeclaration;
import asmeta.transitionrules.basictransitionrules.Rule;

public class ChooseRuleCounter {
	
	private static final String ASM_EXAMPLES = "../../../../asm_examples";
	
	/*
	 * Change the following private fields as needed
	 */
	private static final boolean SEARCH_BY_STRING = false;
	
	private static final String INPUT_LIST = "data/model_list.txt";
	private static final String OUTUPT_LIST = "data/model_list_choose.txt";
	
	/**
	 * Entry point.
	 *
	 * @param args unused
	 */
	public static void main(String[] args) {
		// Read the file
		List<String> lines;
		try {
			lines = Files.readAllLines(Paths.get(INPUT_LIST));
			System.out.println("Loaded " + lines.size() + " entries from model list.");
		} catch (IOException e) {
			System.out.println("Falied to load " + INPUT_LIST + ".\n" + e);
			return;
		}
		// For on the lines, skipping commented ones
		List<String> searchByRuleLines = new ArrayList<>();
		List<String> searchByStringLines = new ArrayList<>();
		for (String line : lines) {
			// Skip commented asms
			if (line.isEmpty() || line.startsWith("//"))
				continue;
			// Retrieve asm
			String asmPath = Paths.get(ASM_EXAMPLES).resolve(line).toString().replace('\\', '/');
			File asmFile = new File(asmPath);
			// Parse asm and check for rule
			boolean ruleFound = false;
			try {
				ruleFound = containsInternalNonDeterminism(asmFile);
				if (ruleFound)
					searchByStringLines.add(line);
			} catch (Exception e) {
				searchByRuleLines.add("//check manually: " + line);
			}
			if (ruleFound) {
				System.out.println("Adding " + line);
				searchByRuleLines.add(line);
			}
			
		}
		// Write new list
		System.out.println("Writing to " + OUTUPT_LIST);
		FileOutputStream os;
		try {
			os = new FileOutputStream(OUTUPT_LIST);
			String initialComment = "// total ASM with " + CHOOSE_RULE_CLASS.toString() +  ": " + searchByRuleLines.size() + System.lineSeparator();
	        os.write(initialComment.getBytes());
	        os.write(System.lineSeparator().getBytes());
	        for (String line: searchByRuleLines) {
	        	os.write(line.getBytes());
	        	os.write(System.lineSeparator().getBytes());
	        }
	        if (SEARCH_BY_STRING) {
				String stringSearchComment = System.lineSeparator() + System.lineSeparator() + "// total ASM with '" + CHOOSEONE_STRING +  "': " + searchByStringLines.size() + System.lineSeparator();
		        os.write(stringSearchComment.getBytes());
		        os.write(System.lineSeparator().getBytes());
		        for (String line: searchByStringLines) {
		        	os.write(line.getBytes());
		        	os.write(System.lineSeparator().getBytes());
		        }
		        os.close();
	        }
		} catch (Exception e) {
			e.printStackTrace();
		}
		System.out.println("Finished");
	}
	
	
	private static final Class<? extends Rule> CHOOSE_RULE_CLASS = ChooseRule.class;
	private static final String CHOOSEONE_STRING = "chooseone";
	
	public static boolean containsInternalNonDeterminism(File asmFile)
			throws Exception {
		AsmCollection asms = ASMParser.setUpReadAsm(asmFile);
		Asm flattened = ImportFlattener.flatten(asms, asmFile.getAbsoluteFile().getParent());
		EList<RuleDeclaration> ruleDeclarations = flattened.getBodySection().getRuleDeclaration();
		for (RuleDeclaration ruleDecl : ruleDeclarations) {
			List<Rule> a = RuleExtractorFromMacroDecl.getAllContainedRules((MacroDeclaration) ruleDecl);
			if (a.stream().anyMatch(rule -> CHOOSE_RULE_CLASS.isInstance(rule))) {
				return true;
			}
		}
		if (SEARCH_BY_STRING) {
			StringWriter out = new StringWriter();
			PrintWriter st = new PrintWriter(out);
			AsmPrinter asmPrint = new AsmPrinter(st);
			asmPrint.visit(flattened);
			// Remove all comments
			String content = out.toString();
			content = content.replaceAll("(?s)/\\*.*?\\*/", "");
			content = content.replaceAll("(?m)//.*?$", "");
			if (content.contains(CHOOSEONE_STRING)) {
				return true;
			}
		}
		return false;
	}

}
