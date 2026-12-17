package org.asmeta.vscode.server;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.asmeta.vscode.server.AsmetaValidator.Problem;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class AsmetaValidatorTest {

    private static Path model(String name) throws Exception {
        return Path.of(AsmetaValidatorTest.class.getResource("/models/cases/" + name + ".asm").toURI());
    }

    @Test
    void validModelHasNoProblems() throws Exception {
        assertEquals(List.of(), AsmetaValidator.validate(model("Valid")).problems());
    }

    @Test
    void emptyFileHasNoProblems(@TempDir Path dir) throws Exception {
        // The parser accepts a file with no module; reading its names must not fail.
        Path empty = Files.writeString(dir.resolve("Empty.asm"), "");
        assertEquals(List.of(), AsmetaValidator.validate(empty).problems());
    }

    // One file per kind of error, with the position and a fragment of the expected message.
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "Syntax       | 10 | 3  | Unexpected \"endpar\"",
        "Undecl       | 9  | 3  | Location Term (foo)",
        "Types        | 9  | 8  | must be compatible",
        "BadImport    | 2  | 8  | NoSuchLib",
        "NameMismatch | 1  | 5  | is not equal to the asm name",
        "Lexical      | 9  | 14 | Unexpected character '#'",
    })
    void brokenModelReportsPositionAndMessage(String file, int line, int column, String fragment) throws Exception {
        List<Problem> problems = AsmetaValidator.validate(model(file)).problems();
        assertEquals(1, problems.size());
        Problem p = problems.get(0);
        assertEquals(line, p.line(), "line");
        assertEquals(column, p.column(), "column");
        assertTrue(p.message().contains(fragment), p.message());
        assertFalse(p.message().contains("Line:"), "position must be removed from the message");
        assertFalse(p.message().contains("Impl@"), "internal objects must be removed from the message");
    }

    @Test
    void messageWithoutPositionGoesToFirstLine() {
        Problem p = AsmetaValidator.toProblem(new RuntimeException("something went wrong"));
        assertEquals(1, p.line());
        assertEquals(1, p.column());
    }

    @Test
    void emptyBracketsLeftByInternalObjectsAreRemoved() {
        Problem p = AsmetaValidator.toProblem(new RuntimeException(
            "Error: static function f contains (dynamic) [asmeta.x.AgentDomainImpl@5976e7 (name: Agent)] in its definition Line: 12 column: 3"));
        assertEquals("static function f contains (dynamic) in its definition", p.message());
    }

    @Test
    void endOfFileIsReportedInWords() {
        Problem p = AsmetaValidator.toProblem(new RuntimeException(
            "Encountered \"<EOF>\" at line 20, column 3. Was expecting: \"endlet\" ..."));
        assertEquals("Unexpected end of file. Was expecting: \"endlet\" ...", p.message());
    }

    @Test
    void unclosedStringIsReportedInWords() {
        // A file ending with: function s = "abc
        Problem p = AsmetaValidator.toProblem(new RuntimeException(
            "Lexical error at line 6, column 0.  Encountered: <EOF> after prefix \"\\\"abc\\n\""));
        assertEquals("Lexical error. Unexpected end of file inside a string or character literal", p.message());
    }

    @Test
    void errorInsideAnImportedModuleIsReportedOnTheImportLine() throws Exception {
        // ImportsBroken.asm, line 3: "import sub/BrokenLib"; BrokenLib.asm has a stray endpar at line 9, column 3.
        List<Problem> problems = AsmetaValidator.validate(model("ImportsBroken")).problems();
        assertEquals(1, problems.size());
        Problem p = problems.get(0);
        assertEquals(3, p.line(), "line of the import, not of the error inside the module");
        assertEquals(8, p.column());
        assertTrue(p.message().contains("BrokenLib"), p.message());
        assertTrue(p.message().contains("at line 9, column 3"), "the position inside the module stays in the message");

        // The diagnostic also links to the error inside the module.
        assertNotNull(p.related());
        assertEquals("BrokenLib.asm", p.related().file().getFileName().toString());
        assertEquals(9, p.related().line());
        assertEquals(3, p.related().column());
    }

    @Test
    void errorDeepInAChainOfImportsLinksToTheModuleWhereItIs() throws Exception {
        // chain/Main.asm imports lib/A, A imports B, and B has a stray endpar at line 6, column 2.
        // Files in resources, not in a @TempDir: the parser leaves B.asm open after the error,
        // and Windows cannot delete an open file.
        Path main = model("chain/Main");
        Problem p = AsmetaValidator.validate(main).problems().get(0);
        assertEquals(2, p.line(), "the import of A in Main");
        assertTrue(p.message().startsWith("Error in imported module B.asm:"), p.message());
        assertEquals("B.asm", p.related().file().getFileName().toString(), "not A.asm");
        assertEquals(6, p.related().line());
        assertEquals(2, p.related().column());
    }

    @Test
    void missingImportHasNoRelatedLocation() throws Exception {
        // "import not found": there is no module file to link to.
        Problem p = AsmetaValidator.validate(model("BadImport")).problems().get(0);
        assertNull(p.related());
        assertEquals("Import not found: ../STDL/NoSuchLib", p.message());
    }

    @Test
    void errorInTheFileItselfHasNoRelatedLocation() throws Exception {
        assertNull(AsmetaValidator.validate(model("Syntax")).problems().get(0).related());
    }
}
