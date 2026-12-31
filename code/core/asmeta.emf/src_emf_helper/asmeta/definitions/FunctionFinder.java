package asmeta.definitions;

import java.util.List;
import java.util.stream.Collectors;

import asmeta.definitions.Function;
import asmeta.structure.Asm;

public class FunctionFinder {

	// search for a function in an asm by name
	public static Function getFunctionByName(String functionName, Asm asm) {
		List<Function> candidates = asm.getHeaderSection().getImportClause().stream()
				.flatMap(clause -> clause.getImportedFunction().stream()).filter(f -> functionName.equals(f.getName()))
				.collect(Collectors.toList());
		if (candidates.isEmpty())
			return null;
		if (candidates.size() == 1)
			return candidates.getFirst();
		throw new RuntimeException("function " + functionName + " too many candidates ");
	}

}
