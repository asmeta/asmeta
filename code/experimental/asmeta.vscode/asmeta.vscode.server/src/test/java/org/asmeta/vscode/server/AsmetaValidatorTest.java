package org.asmeta.vscode.server;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.util.List;

import org.asmeta.vscode.server.AsmetaValidator.Problem;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class AsmetaValidatorTest {

    private static Path model(String name) throws Exception {
        return Path.of(AsmetaValidatorTest.class.getResource("/models/testes/" + name + ".asm").toURI());
    }

    @Test
    void validModelHasNoProblems() throws Exception {
        assertEquals(List.of(), AsmetaValidator.validate(model("Valid")).problems());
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
}
