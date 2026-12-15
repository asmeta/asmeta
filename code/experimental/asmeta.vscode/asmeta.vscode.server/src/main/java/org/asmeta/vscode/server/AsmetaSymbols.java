package org.asmeta.vscode.server;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import asmeta.AsmCollection;
import asmeta.definitions.Function;
import asmeta.definitions.RuleDeclaration;
import asmeta.definitions.domains.AnyDomain;
import asmeta.definitions.domains.Domain;
import asmeta.definitions.domains.EnumTd;
import asmeta.structure.Asm;

/**
 * The names declared in a parsed model and in the modules it imports, as plain data.
 * Copied out of the parser's model right after parsing, because the parser reuses
 * static state on the next parse.
 */
public final class AsmetaSymbols {

    public enum Kind { DOMAIN, ENUM_CONSTANT, FUNCTION, RULE }

    /** A declared name. module declares it; local is true when that is the parsed file itself. */
    public record Symbol(String name, Kind kind, String detail, String module, boolean local) {}

    private AsmetaSymbols() {}

    public static List<Symbol> from(AsmCollection model) {
        List<Symbol> symbols = new ArrayList<>();
        String main = model.getMain().getName();
        for (Asm asm : model) {
            String module = asm.getName();
            boolean local = module.equals(main);
            var signature = asm.getHeaderSection().getSignature();

            for (Domain domain : signature.getDomain()) {
                if (domain instanceof AnyDomain) continue;   // generic placeholders (D, D1...) of the libraries
                symbols.add(new Symbol(domain.getName(), Kind.DOMAIN, domainKind(domain) + " " + domain.getName(), module, local));
                if (domain instanceof EnumTd enumDomain) {
                    enumDomain.getElement().forEach(element -> symbols.add(new Symbol(
                            element.getSymbol(), Kind.ENUM_CONSTANT, domain.getName(), module, local)));
                }
            }

            // Library functions are often overloaded (plus on Integer, Real...): one symbol per name.
            Map<String, List<Function>> byName = signature.getFunction().stream()
                    .collect(Collectors.groupingBy(Function::getName, LinkedHashMap::new, Collectors.toList()));
            byName.forEach((name, overloads) -> {
                String detail = functionSignature(overloads.get(0));
                if (overloads.size() > 1) detail += " (+" + (overloads.size() - 1) + " overloads)";
                symbols.add(new Symbol(name, Kind.FUNCTION, detail, module, local));
            });

            if (asm.getBodySection() != null) {
                for (RuleDeclaration rule : asm.getBodySection().getRuleDeclaration()) {
                    symbols.add(new Symbol(rule.getName(), Kind.RULE, ruleSignature(rule), module, local));
                }
            }
        }
        return symbols;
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

    /** "enum domain", "abstract domain"... from the model class name (EnumTdImpl, AbstractTdImpl...). */
    private static String domainKind(Domain domain) {
        String type = domain.getClass().getSimpleName().replace("Impl", "");
        if (type.equals("EnumTd")) return "enum domain";
        if (type.equals("AbstractTd")) return "abstract domain";
        if (type.equals("ConcreteDomain")) return "domain";
        return "basic domain";   // Integer, Boolean, Agent... of the standard library
    }

    /** "controlled balance: NumCard -> Integer", the declaration as written in the signature. */
    static String functionSignature(Function f) {
        String kind = f.getClass().getSimpleName().replace("FunctionImpl", "").toLowerCase();
        String domain = f.getDomain() == null ? "" : f.getDomain().getName() + " -> ";
        return kind + " " + f.getName() + ": " + domain + f.getCodomain().getName();
    }

    /** "rule r_move($a in Agent)". */
    static String ruleSignature(RuleDeclaration rule) {
        String params = rule.getVariable().stream()
                .map(v -> v.getName() + " in " + v.getDomain().getName())
                .collect(Collectors.joining(", "));
        return "rule " + rule.getName() + (params.isEmpty() ? "" : "(" + params + ")");
    }
}
