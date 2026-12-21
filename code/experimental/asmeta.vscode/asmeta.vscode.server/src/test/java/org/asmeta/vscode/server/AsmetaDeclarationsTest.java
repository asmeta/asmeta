package org.asmeta.vscode.server;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;

import org.asmeta.vscode.server.AsmetaDeclarations.Declaration;
import org.asmeta.vscode.server.AsmetaSymbols.Kind;
import org.asmeta.vscode.server.AsmetaSymbols.Symbol;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class AsmetaDeclarationsTest {

    private static Path model(String name) throws Exception {
        return Path.of(AsmetaDeclarationsTest.class.getResource("/models/cases/" + name + ".asm").toURI());
    }

    // Valid.asm:
    //  4 |	enum domain State = { IDLE | BUSY }
    //  5 |	controlled st: State
    //  6 |	controlled n: Integer
    //  8 |	main rule r_main =
    //  9 |		st := BUSY            <- a use of st and BUSY, not a declaration
    @ParameterizedTest
    @CsvSource({
        "st,     FUNCTION,      5, 13",
        "n,      FUNCTION,      6, 13",
        "State,  DOMAIN,        4, 14",
        "IDLE,   ENUM_CONSTANT, 4, 24",
        "BUSY,   ENUM_CONSTANT, 4, 31",
        "r_main, RULE,          8, 12",
    })
    void findsTheDeclarationNotAUse(String name, Kind kind, int line, int column) throws Exception {
        Path file = model("Valid");
        assertEquals(new Declaration(file, line, column), AsmetaDeclarations.find(file, kind, name).orElseThrow());
    }

    @Test
    void findsDeclarationsInImportedModules() throws Exception {
        Symbol and = AsmetaSymbols.find(AsmetaValidator.validate(model("Valid")).symbols(), "and").orElseThrow();
        Declaration d = AsmetaDeclarations.find(and.file(), and.kind(), "and").orElseThrow();
        assertEquals("StandardLibrary.asm", d.file().getFileName().toString());
        // StandardLibrary.asm line 170: "\tstatic and: Prod(Boolean, Boolean) -> Boolean"
        assertEquals(170, d.line());
        assertEquals(9, d.column());
    }

    @Test
    void worksOnFilesThatDoNotParse() throws Exception {
        // Types.asm has a type error, but its declarations can still be found.
        assertTrue(AsmetaDeclarations.find(model("Types"), Kind.FUNCTION, "n").isPresent());
    }

    @Test
    void readsFilesThatAreNotValidUtf8() throws Exception {
        // Latin1.asm has a Latin-1 byte in a comment on line 2; the parser accepts it.
        Path file = model("Latin1");
        assertEquals(new Declaration(file, 7, 13), AsmetaDeclarations.find(file, Kind.FUNCTION, "n").orElseThrow());
        assertEquals(new Declaration(file, 9, 12), AsmetaDeclarations.find(file, Kind.RULE, "r_main").orElseThrow());
    }

    @Test
    void findsDeclarationsInUnsavedText() throws Exception {
        // The editor's text: two lines added at the top and not saved, so n moves from line 6 to 8.
        Path file = model("Valid");
        String text = "\n\n" + Files.readString(file);
        assertEquals(new Declaration(file, 8, 13), AsmetaDeclarations.find(file, text, Kind.FUNCTION, "n").orElseThrow());
    }

    @Test
    void unknownNameIsNotFound() throws Exception {
        assertTrue(AsmetaDeclarations.find(model("Valid"), Kind.FUNCTION, "doesNotExist").isEmpty());
    }
}
