package org.asmeta.xt.validator;

import java.io.FileOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;

import org.apache.log4j.Logger;

// the results of the validation, i.e. the list of scenarios that fail and the
// mutation score
public class ValidationResults {
	
	private static Logger logger = Logger.getLogger(AsmetaV.class);

	public List<String> failedScenarios;
	// store the last mutation score computed, it is a map from the name of the ASM
	// to a pair of integers,
	// the first is the number of killed mutants, the second is the total number of
	// mutants
	public Map<String, Entry<Integer, Integer>> mutationScore;

	// get all rules covered by a set of string
	// contains also the name of the spec
	// TRUE -> it is covered , FALSE -> it is not
	public Map<String, Boolean> allCoveredRules;

	// coverage results
	public CoverageResults coverageResults;

	public static final String[] HEADERS = { "execution_id", "asm_name", "rule_signature", "tot_branches",
	"covered_true_branches", "covered_false_branches", "tot_rules", "covered_rules", "tot_update_rules",
	"covered_update_rules", "tot_forall_rules", "covered_zero_iter_forall_rule", "covered_one_iter_forall_rule",
	"covered_multiple_iter_forall_rule", "failing_scenarios" };

	public ValidationResults(List<String> failedScenarios, Map<String, Boolean> allCoveredRules,
			CoverageResults coverageResults, Map<String, Entry<Integer, Integer>> mutationScore) {
		this.failedScenarios = Collections.unmodifiableList(failedScenarios);
		this.mutationScore = Collections.unmodifiableMap(mutationScore);
		this.allCoveredRules = Collections.unmodifiableMap(allCoveredRules);
		this.coverageResults = coverageResults;
	}

	public List<String> getCSVLines(String execId){
		List<String[]> rows = printToLogger(execId, allCoveredRules, coverageResults, failedScenarios);
		List<String> results = new ArrayList<>();
		for (String[] row : rows)
			results.add(String.join(",", row));
		return results;		
	}
		
	/**
	 * print coverage on log and eventually on file in csv format.
	 *
	 * @param execId           the id of the execution, it will be put as the first
	 *                         column of the csv file
	 * @param coveredRules     the list of covered rules for which the coverage
	 *                         should be print
	 * @param validationResult the result of the validation process containing the
	 *                         data about the rules coverage
	 * @param printToCsv       print it to csv?
	 * @param csvPath          path of the file where to write the coverage data in
	 *                         csv format
	 * @param failedScenarios  list of the scenarios that fails
	 * 
	 */
	static void printCoverage(String execId, Map<String, Boolean> coveredRules, CoverageResults validationResult,
			boolean printToCsv, String csvPath, List<String> failedScenarios) {
		//
		List<String[]> rows = printToLogger(execId, coveredRules, validationResult, failedScenarios);
		if (printToCsv) {
			logger.info("Writing to csv: " + csvPath);
			logger.info("");
			try {
				if (Files.notExists(Paths.get(csvPath).getParent())) {
					Files.createDirectories(Paths.get(csvPath).getParent());
				}
				boolean fileExists = Files.exists(Paths.get(csvPath));
				FileOutputStream fos = new FileOutputStream(csvPath, true);
				PrintStream ps = new PrintStream(fos);
				// If the file did not exist or is empty, start printing the headers
				if (!fileExists || Files.size(Paths.get(csvPath)) == 0)
					ps.println(String.join(",", ValidationResults.HEADERS));
				for (String[] row : rows)
					ps.println(String.join(",", row));
				ps.close();
			} catch (IOException e) {
				e.printStackTrace();
			}
		}
	}

	private static List<String[]> printToLogger(String execId, Map<String, Boolean> coveredRules,
			CoverageResults validationResult, List<String> failedScenarios) {
		List<String[]> rows = new ArrayList<>();
		logger.info("\n** Coverage Info: **");
		logger.info("** covered rules: **");
		// Collect and print coverage information for all covered rules
		for (Entry<String, Boolean> rule : coveredRules.entrySet()) {
			if (Boolean.TRUE.equals(rule.getValue())) {
				String[] row = new String[ValidationResults.HEADERS.length];
				String completeRuleName = rule.getKey();
				String asmName = completeRuleName.substring(0, completeRuleName.indexOf(':'));
				String signature = completeRuleName.substring(completeRuleName.lastIndexOf(':') + 1);
				logger.info(completeRuleName);
				row[0] = execId;
				row[1] = asmName;
				row[2] = formatForCsv(signature);
				if (validationResult == null) {
					logger.info("-> no information coverage metrics can be displayed");
					for (int i = 3; i < row.length; i++)
						row[i] = "ERR";
				} else {
					BranchCovData branchData = validationResult.getBranchData().get(rule.getKey());
					RuleCovData ruleData = validationResult.getRuleData().get(rule.getKey());
					UpdateCovData updateData = validationResult.getUpdateData().get(rule.getKey());
					ForallCovData forallData = validationResult.getForallData().get(rule.getKey());
					if (branchData.tot != 0) {
						float branchCoverage = ((float) branchData.coveredT.size() + branchData.coveredF.size())
								/ (branchData.tot * 2) * 100;
						logger.info(formatCoverage("branch", branchCoverage));
					} else {
						logger.info(formatUndefCoverage("branch", "branches"));
					}
					if (ruleData.tot != 0) {
						float ruleCoverage = ((float) ruleData.covered.size() / ruleData.tot) * 100;
						logger.info(formatCoverage("rule", ruleCoverage));
					} else {
						logger.info(formatUndefCoverage("rule", "rules"));
					}
					if (updateData.tot != 0) {
						float updateCoverage = ((float) updateData.covered.size() / updateData.tot) * 100;
						logger.info(formatCoverage("update rule", updateCoverage));
					} else {
						logger.info(formatUndefCoverage("update rule", "update rules"));
					}
					if (forallData.tot != 0) {
						float loopCoverage = ((float) forallData.zeroIterations.size() + forallData.oneIteration.size()
								+ forallData.multipleIterations.size()) / (forallData.tot * 3) * 100;
						logger.info(formatCoverage("forall rule", loopCoverage));
					} else {
						logger.info(formatUndefCoverage("forall rule", "forall rules"));
					}
					row[3] = Integer.toString(branchData.tot);
					row[4] = Integer.toString(branchData.coveredT.size());
					row[5] = Integer.toString(branchData.coveredF.size());
					row[6] = Integer.toString(ruleData.tot);
					row[7] = Integer.toString(ruleData.covered.size());
					row[8] = Integer.toString(updateData.tot);
					row[9] = Integer.toString(updateData.covered.size());
					row[10] = Integer.toString(forallData.tot);
					row[11] = Integer.toString(forallData.zeroIterations.size());
					row[12] = Integer.toString(forallData.oneIteration.size());
					row[13] = Integer.toString(forallData.multipleIterations.size());
				}
				row[14] = failedScenarios.isEmpty() ? "none" : formatForCsv(String.join(",", failedScenarios));
				rows.add(row);
			}
		}
		logger.info("** NOT covered rules: **");
		for (Entry<String, Boolean> rule : coveredRules.entrySet())
			if (Boolean.FALSE.equals(rule.getValue()))
				logger.info(rule.getKey());
		logger.info("");
		return rows;
	}

	static void printMutationScore(Map<String, Entry<Integer, Integer>> mutationScore) {
		logger.info("\n** Mutation Score Info: **");
		for (Entry<String, Entry<Integer, Integer>> entry : mutationScore.entrySet()) {
			int killed = entry.getValue().getKey();
			int mutants = entry.getValue().getValue();
			String score = mutants == 0 ? "-" : String.format(Locale.US, "%.2f%%", ((float) killed) / mutants * 100);
			logger.info(String.format(Locale.US, "-> %-22s %s (%d/%d)", entry.getKey() + ":", score, killed, mutants));
		}
		logger.info("");
	}

	
	static String formatCoverage(String covName, float covVal) {
		return String.format(Locale.US, "-> %-22s %6.2f%%", covName + " coverage:", covVal);
	}

	static String formatUndefCoverage(String covName, String covElem) {
		return String.format(Locale.US, "-> %-22s %s", covName + " coverage:", "- (no " + covElem + " to be covered)");
	}

	/**
	 * Surround with double quotes if the string contains a comma
	 *
	 * @param s the input string
	 * @return the input string surrounded with double quotes if it contains a comma
	 */
	static String formatForCsv(String s) {
		return s.contains(",") ? "\"" + s + "\"" : s;
	}
	
	
	
}