package org.asmeta.vscode.server;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.util.List;

import org.asmeta.vscode.server.AsmetaSymbols.Kind;
import org.asmeta.vscode.server.AsmetaSymbols.Symbol;
import org.junit.jupiter.api.Test;

class AsmetaSymbolsTest {

    private static Path model(String name) throws Exception {
        return Path.of(AsmetaSymbolsTest.class.getResource("/models/testes/" + name + ".asm").toURI());
    }

    private static List<Symbol> symbolsOf(String name) throws Exception {
        return AsmetaValidator.validate(model(name)).symbols();
    }

    private static Symbol find(List<Symbol> symbols, String name) {
        return symbols.stream().filter(s -> s.name().equals(name)).findFirst()
                .orElseThrow(() -> new AssertionError("missing symbol " + name));
    }

    @Test
    void namesDeclaredInTheFile() throws Exception {
        List<Symbol> symbols = symbolsOf("Valid");
        Path file = model("Valid").toAbsolutePath().normalize();
        assertEquals(new Symbol("State", Kind.DOMAIN, "enum domain State", "Valid", true, file), find(symbols, "State"));
        assertEquals(new Symbol("BUSY", Kind.ENUM_CONSTANT, "State", "Valid", true, file), find(symbols, "BUSY"));
        assertEquals(new Symbol("n", Kind.FUNCTION, "controlled n: Integer", "Valid", true, file), find(symbols, "n"));
        assertEquals(new Symbol("r_main", Kind.RULE, "rule r_main", "Valid", true, file), find(symbols, "r_main"));
    }

    @Test
    void namesFromTheStandardLibrary() throws Exception {
        List<Symbol> symbols = symbolsOf("Valid");
        Symbol and = find(symbols, "and");
        assertEquals(Kind.FUNCTION, and.kind());
        assertEquals("StandardLibrary", and.module());
        assertFalse(and.local());
        assertTrue(find(symbols, "plus").detail().contains("overloads"), "overloads are merged into one symbol");
        assertTrue(symbols.stream().noneMatch(s -> s.name().equals("D1")), "generic domains are left out");
        assertEquals("abstract domain Agent", find(symbols, "Agent").detail(), "declared abstract in the library");
    }

    @Test
    void fileWithErrorsHasNoSymbols() throws Exception {
        assertEquals(List.of(), symbolsOf("Types"));
    }

    @Test
    void hoverShowsTheDeclarationAndWhereItComesFrom() throws Exception {
        List<Symbol> symbols = symbolsOf("Valid");
        assertEquals("```asmetal\ncontrolled n: Integer\n```",
                AsmetaSymbols.hoverText(AsmetaSymbols.find(symbols, "n").orElseThrow()));
        assertEquals("```asmetal\nBUSY: State\n```",
                AsmetaSymbols.hoverText(AsmetaSymbols.find(symbols, "BUSY").orElseThrow()));
        assertTrue(AsmetaSymbols.hoverText(AsmetaSymbols.find(symbols, "and").orElseThrow())
                .endsWith("from `StandardLibrary`"));
        assertTrue(AsmetaSymbols.find(symbols, "doesNotExist").isEmpty());
    }

    @Test
    void importedNamesKnowTheirFile() throws Exception {
        Symbol and = find(symbolsOf("Valid"), "and");
        // Valid.asm imports ../STDL/StandardLibrary, relative to its own folder.
        Path expected = model("Valid").getParent().resolve("../STDL/StandardLibrary.asm").toAbsolutePath().normalize();
        assertEquals(expected, and.file());
    }
}
