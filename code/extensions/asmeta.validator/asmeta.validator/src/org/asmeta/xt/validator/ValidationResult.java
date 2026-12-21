package org.asmeta.xt.validator;

import java.util.Map;
import java.util.Set;

/**
 * This class represents the result of the validation process. It contains
 * information about whether the validation check succeeded, as well as coverage
 * data.
 *
 */
public class ValidationResult {
	private boolean checkSucceeded;
	Map<String, BranchCovData> branchData;
	Map<String, RuleCovData> ruleData;
	Map<String, UpdateCovData> updateData;
	Map<String, ForallCovData> forallData;

	public boolean isCheckSucceeded() {
		return checkSucceeded;
	}

	public void setCheckSucceeded(boolean checkSucceeded) {
		this.checkSucceeded = checkSucceeded;
	}

	public Map<String, BranchCovData> getBranchData() {
		return branchData;
	}

	public void setBranchData(Map<String, BranchCovData> branchData) {
		this.branchData = branchData;
	}
	
	public Map<String, RuleCovData> getRuleData() {
		return ruleData;
	}

	/** Returns the total rule count for a macro with recorded coverage. */
	public int getTotalRules(String macroName) {
		return ruleData.get(macroName).tot;
	}

	/** Returns the covered rule indices for a macro with recorded coverage. */
	public Set<Integer> getCoveredRules(String macroName) {
		return Set.copyOf(ruleData.get(macroName).covered);
	}

	public void setRuleData(Map<String, RuleCovData> ruleData) {
		this.ruleData = ruleData;
	}

	public Map<String, UpdateCovData> getUpdateData() {
		return updateData;
	}

	public void setUpdateData(Map<String, UpdateCovData> updateData) {
		this.updateData = updateData;
	}

	public Map<String, ForallCovData> getForallData() {
		return forallData;
	}

	public void setForallData(Map<String, ForallCovData> forallData) {
		this.forallData = forallData;
	}
}
