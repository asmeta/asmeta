package asmeta.ai.propgen;

import static java.util.stream.Collectors.joining;

import java.nio.file.Files;
import java.nio.file.Path;
import java.io.BufferedReader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.asmeta.nusmv.main.AsmetaSMV;
import org.asmeta.nusmv.util.AsmetaSMVOptions;
import org.asmeta.parser.ASMParser;
import org.eclipse.emf.common.util.EList;
import org.json.simple.JSONObject;
import org.json.simple.JSONValue;
import org.json.simple.parser.JSONParser;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import asmeta.ai.propgen.llm.LlmClient;
import asmeta.ai.propgen.llm.OllamaClient;
import asmeta.ai.propgen.llm.OpenAiClient;
import asmeta.definitions.LtlSpec;
import asmeta.definitions.Property;

class TestRExAI {
	private static final Path RESOURCES = Path.of("resources");
	private static final Path SPECIFICATIONS = RESOURCES.resolve("RExAI");
	private static final int MAX_ATTEMPTS = 3;
	private static final Pattern MAIN_RULE = Pattern.compile("(?m)^\\h*main\\h+rule\\b");

	private record Requirement(String id, String text) {}

	private static final List<Requirement> REQUIREMENTS = List.of(
			new Requirement("R11bis", "if the landing "
					+ "gear command handle has been pushed DOWN and stays DOWN, then "
					+ "eventually the gears will be locked down and the doors will be seen closed."),
			new Requirement("R12bis", " if the landing "
					+ "gear command handle has been pushed UP and stays UP, then eventually "
					+ "the gears will be locked retracted and the doors will be seen closed."),
			new Requirement("R21", "if the landing gear "
					+ "command handle remains in the DOWN position, then retraction sequence "
					+ "is not observed."),
			new Requirement("R22", " if the landing gear "
					+ "command handle remains in the UP position, then outgoing sequence is not "
					+ "observed."),
			new Requirement("R31", "the stimulation"
					+ "of the gears outgoing or the retraction electro-valves can only happen when"
					+ "the three doors are locked open."),
			new Requirement("R32", "the stimulation of "
					+ "the doors opening or closure electro-valves can only happen when the three "
					+ "gears are locked down or up."),
			new Requirement("R41", "opening and closure doors electro-valves are not stimulated simultaneously"),
			new Requirement("R42", "outgoing and "
					+ "retraction gears electro-valves are not stimulated simultaneously"),
			new Requirement("R51", "it is not possible "
					+ "to stimulate the maneuvering electro-valve (opening, closure, outgoing or "
					+ "retraction) without stimulating the general electro-valve."));

	@Test
	@Tag("TestToMavenSkip")
	void runExperiment(@TempDir Path temp) throws Exception {
		JSONObject config;
		/* Example of config file:
		{ 
		"ollamaUrl": "http://193.204.253.36:11434",
		"openai": "sk-proj-..."
		}
		*/
		try (BufferedReader reader = Files.newBufferedReader(RESOURCES.resolve("keys.json"))) {
			config = (JSONObject) new JSONParser().parse(reader);
		}
		String ollamaUrl = (String) config.get("ollamaUrl");
		String openaiKey = (String) config.get("openai");
		Map<String, LlmClient> models = new LinkedHashMap<>();
		for (String name : List.of("gpt-oss:120b", "qwen4:latest")) {
			System.out.println("Checking availability of Ollama model " + name);
			OllamaClient ollama = new OllamaClient(ollamaUrl, null);
			ollama.setModel(name);
			models.put(name, ollama);
		}
		OpenAiClient openai = new OpenAiClient(openaiKey);
		openai.setModel("gpt-5.4");
		models.put("gpt-5.4", openai);
		runExperiment(temp, models, SPECIFICATIONS.resolve("table3-results.json"));
	}

	private void runExperiment(Path temp, Map<String, LlmClient> models, Path report) throws Exception {
		Path workingDir = Files.createDirectory(temp.resolve("RExAI"));
		for (String library : List.of("StandardLibrary.asm", "LTLLibrary.asm")) {
			Files.copy(RESOURCES.resolve(library), temp.resolve(library));
		}
		List<Map<String, Object>> results = new ArrayList<>();
		try (Stream<Path> files = Files.list(SPECIFICATIONS)) {
			for (Path spec : files.filter(p -> p.toString().endsWith(".asm")).sorted().toList()) {
				String fileName = spec.getFileName().toString();
				String source = Files.readString(spec);
				Matcher mainRule = MAIN_RULE.matcher(source);
				if (!mainRule.find()) {
					throw new IllegalArgumentException("Missing main rule in " + spec);
				}
				int insertion = mainRule.start();
				Path asmModelPath = workingDir.resolve(fileName);
				List<Requirement> requirements = fileName.equals("GM.asm") ? REQUIREMENTS.subList(0, 4) : REQUIREMENTS;
				for (Entry<String, LlmClient> model : models.entrySet()) {
					NLtoTLOperation translation = new NLtoTLOperation(model.getValue());
					for (Requirement requirement : requirements) {
						List<Map<String, String>> attempts = new ArrayList<>();
						results.add(Map.of("spec", fileName, "model", model.getKey(),
								"requirement", requirement.id(), "attempts", attempts));
						for (int i = 0; i < MAX_ATTEMPTS; i++) {
							System.out.println(fileName + " " + model.getKey() + " " + requirement.id()
									+ " [" + (i + 1) + "/" + MAX_ATTEMPTS + "] Generating LTL");
							String response = translation.generate(spec.toString(), requirement.text(), PropertyType.LTLPROP, true);
							String ltl = Objects.toString(response, "").strip();
							System.out.println("Generated LTL: " + (ltl.isEmpty() ? "(empty response)" : ltl));
							Map<String, String> attempt = new LinkedHashMap<>();
							attempt.put("ltl", ltl);
							attempt.put("result", "");
							attempts.add(attempt);
							Files.writeString(asmModelPath, source.substring(0, insertion) + ltl + "\n"
									+ source.substring(insertion));
							String result = check(asmModelPath);
							attempt.put("result", result);
							System.out.println("Attempt result: " + result);
							if (result.equals("pass")) {
								break;
							}
						}
						System.out.println(fileName + " " + model.getKey() + " " + requirement.id()
								+ " (" + attempts.size() + " attempts)");
					}
				}
			}
		} finally {
			Files.createDirectories(report.getParent());
			Files.writeString(report, results.stream().map(JSONValue::toJSONString)
					.collect(joining(",\n", "[\n", "\n]\n")));
			System.out.println("Saved " + results.size() + " results to " + report.toAbsolutePath());
		}
	}

	private String check(Path candidate) throws Exception {
		try {
			EList<Property> properties = ASMParser.setUpReadAsm(candidate.toFile()).getMain().getBodySection().getProperty();
			if (properties.size() != 1 || !(properties.getFirst() instanceof LtlSpec)) {
				return "invalid_ltl";
			}
		} catch (Exception e) {
			return "invalid_ltl";
		}

		AsmetaSMV smv = new AsmetaSMV(candidate.toFile());
		AsmetaSMVOptions.setSolverPath(System.getenv("NUSMV_PATH"));
		try {
			smv.translation();
		} catch (Exception e) {
			System.out.println("AsmetaSMV translation error: " + e.getMessage());
			return "smv_error";
		}
		smv.createNuSMVfile();
		smv.executeNuSMV();
		List<Boolean> verdicts = smv.mv.getNuSmvPropsResults();
		if (verdicts.size() != 1) {
			throw new IllegalStateException("Expected one model-checking result for " + candidate);
		}
		return verdicts.getFirst() ? "pass" : "fail";
	}
}
