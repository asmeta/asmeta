package org.asmeta.vscode.server;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import asmeta.AsmCollection;
import asmeta.definitions.Function;
import asmeta.definitions.RuleDeclaration;
import asmeta.definitions.domains.AbstractTd;
import asmeta.definitions.domains.AnyDomain;
import asmeta.definitions.domains.ConcreteDomain;
import asmeta.definitions.domains.Domain;
import asmeta.definitions.domains.EnumTd;
import asmeta.structure.Asm;
import asmeta.structure.ImportClause;
import asmeta.transitionrules.turbotransitionrules.TurboDeclaration;

/**
 * The names declared in a parsed model and in the modules it imports, as plain data.
 * Copied out of the parser's model right after parsing, because the parser reuses
 * static state on the next parse.
 */
public final class AsmetaSymbols {

    public enum Kind { DOMAIN, ENUM_CONSTANT, FUNCTION, RULE }

    /**
     * A declared name. module declares it, in file; local is true when that is the parsed file itself.
     */
    public record Symbol(String name, Kind kind, String detail, String module, boolean local, Path file) {}

    private AsmetaSymbols() {}

    public static List<Symbol> from(AsmCollection model, Path mainFile) {
        // An empty file (or one with only comments) parses to no module at all: nothing is declared.
        if (!model.iterator().hasNext()) return List.of();
        List<Symbol> symbols = new ArrayList<>();
        String main = model.getMain().getName();
        Map<String, Path> files = moduleFiles(model, mainFile);
        for (Asm asm : model) {
            String module = asm.getName();
            boolean local = module.equals(main);
            Path file = files.get(module);   // null if the import path could not be resolved
            var signature = asm.getHeaderSection().getSignature();

            for (Domain domain : signature.getDomain()) {
                if (domain instanceof AnyDomain) continue;   // generic placeholders (D, D1...) of the libraries
                symbols.add(new Symbol(domain.getName(), Kind.DOMAIN, domainKind(domain) + " " + domain.getName(), module, local, file));
                if (domain instanceof EnumTd enumDomain) {
                    enumDomain.getElement().forEach(element -> symbols.add(new Symbol(
                            element.getSymbol(), Kind.ENUM_CONSTANT, domain.getName(), module, local, file)));
                }
            }

            // Library functions are often overloaded (plus on Integer, Real...): one symbol per name.
            Map<String, List<Function>> byName = signature.getFunction().stream()
                    .collect(Collectors.groupingBy(Function::getName, LinkedHashMap::new, Collectors.toList()));
            byName.forEach((name, overloads) -> {
                String detail = functionSignature(overloads.get(0));
                if (overloads.size() > 1) detail += " (+" + (overloads.size() - 1) + " overloads)";
                symbols.add(new Symbol(name, Kind.FUNCTION, detail, module, local, file));
            });

            if (asm.getBodySection() != null) {
                for (RuleDeclaration rule : asm.getBodySection().getRuleDeclaration()) {
                    symbols.add(new Symbol(rule.getName(), Kind.RULE, ruleSignature(rule), module, local, file));
                }
            }
        }
        return symbols;
    }

    /**
     * The file of each module in the model. Import paths ("../STDL/StandardLibrary") are relative
     * to the folder of the module that imports them, so they are resolved from the main file outwards.
     * Like the parser: relative to the importing file's folder, or absolute. The parser's last
     * fallback (relative to the JVM's working directory) is left out: it is meaningless for the server.
     */
    static Map<String, Path> moduleFiles(AsmCollection model, Path mainFile) {
        Map<String, Path> files = new HashMap<>();
        files.put(model.getMain().getName(), mainFile.toAbsolutePath().normalize());
        boolean found = true;
        while (found) {   // repeat until no new module is resolved: imports can be nested
            found = false;
            for (Asm asm : model) {
                Path importer = files.get(asm.getName());
                if (importer == null) continue;
                for (ImportClause clause : asm.getHeaderSection().getImportClause()) {
                    String path = clause.getModuleName();
                    String name = Path.of(path).getFileName().toString().replaceFirst("\\.asm$", "");
                    if (files.containsKey(name)) continue;
                    String withExtension = path.endsWith(".asm") ? path : path + ".asm";
                    files.put(name, importer.getParent().resolve(withExtension).normalize());
                    found = true;
                }
            }
        }
        return files;
    }

    /** The symbol called name, preferring the file's own declaration over an imported one. */
    public static Optional<Symbol> find(List<Symbol> symbols, String name) {
        return symbols.stream()
                .filter(s -> s.name().equals(name))
                .min((a, b) -> Boolean.compare(b.local(), a.local()));   // local first
    }

    /** Hover text in Markdown: the declaration as AsmetaL code and, if imported, where it comes from. */
    public static String hoverText(Symbol symbol) {
        String code = symbol.kind() == Kind.ENUM_CONSTANT
                ? symbol.name() + ": " + symbol.detail()   // BUSY: State
                : symbol.detail();
        String text = "```asmetal\n" + code + "\n```";
        return symbol.local() ? text : text + "\n\nfrom `" + symbol.module() + "`";
    }

    /** "enum domain", "abstract domain"... from the type of the domain in the model. */
    private static String domainKind(Domain domain) {
        if (domain instanceof EnumTd) return "enum domain";
        if (domain instanceof AbstractTd) return "abstract domain";   // also Agent and Reserve
        if (domain instanceof ConcreteDomain) return "domain";
        return "basic domain";   // Integer, Boolean, String... of the standard library
    }

    /** "controlled balance: NumCard -> Integer", the declaration as written in the signature. */
    static String functionSignature(Function f) {
        String kind = f.getClass().getSimpleName().replace("FunctionImpl", "").toLowerCase();
        String domain = f.getDomain() == null ? "" : f.getDomain().getName() + " -> ";
        return kind + " " + f.getName() + ": " + domain + f.getCodomain().getName();
    }

    /** "rule r_move($a in Agent)", or "turbo rule ..." for a turbo rule. */
    static String ruleSignature(RuleDeclaration rule) {
        String params = rule.getVariable().stream()
                .map(v -> v.getName() + " in " + v.getDomain().getName())
                .collect(Collectors.joining(", "));
        // "rule r_x" and "macro rule r_x" are the same (a MacroDeclaration); a turbo rule is another kind.
        String keyword = rule instanceof TurboDeclaration ? "turbo rule" : "rule";
        return keyword + " " + rule.getName() + (params.isEmpty() ? "" : "(" + params + ")");
    }
}
