package org.asmeta.vscode.server;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class AsmetaTextTest {

    @Test
    void underlinesTheWholeWord() {
        // "\t\tn := BUSY": BUSY starts at index 7 (0-based)
        assertEquals(4, AsmetaText.wordLength("\t\tn := BUSY", 7));
    }

    @Test
    void underlinesAVariableWithItsDollar() {
        // "\t\t$x := 1": $x starts at index 2
        assertEquals(2, AsmetaText.wordLength("\t\t$x := 1", 2));
    }

    @Test
    void underlinesOneCharacterWhenNotOnAWord() {
        assertEquals(1, AsmetaText.wordLength("\t\tst := BUSY #", 13));   // the '#'
        assertEquals(1, AsmetaText.wordLength("", 0));                    // past the end
    }

    @Test
    void underlinesTheWholeImportPath() {
        // "import ../STDL/NoSuchLib": the path starts at index 7 (0-based)
        assertEquals(17, AsmetaText.pathLength("import ../STDL/NoSuchLib", 7));
    }

    @Test
    void findsTheWordUnderTheCursor() {
        String line = "\t\tif second(challengeMsg($s)) = self then";
        assertEquals("second", AsmetaText.wordAt(line, line.indexOf("second") + 2));          // middle
        assertEquals("challengeMsg", AsmetaText.wordAt(line, line.indexOf("challengeMsg"))); // start
        assertEquals("$s", AsmetaText.wordAt(line, line.indexOf("$s") + 2));                 // end
        assertEquals("", AsmetaText.wordAt(line, line.indexOf("=") + 1));                   // between words
    }
}
