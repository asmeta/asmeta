package org.asmeta.vscode.server;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class AsmetaTextDocumentServiceTest {

    @Test
    void underlinesTheWholeWord() {
        // "\t\tn := BUSY": BUSY starts at index 7 (0-based)
        assertEquals(4, AsmetaTextDocumentService.wordLength("\t\tn := BUSY", 7));
    }

    @Test
    void underlinesOneCharacterWhenNotOnAWord() {
        assertEquals(1, AsmetaTextDocumentService.wordLength("\t\tst := BUSY #", 13));   // the '#'
        assertEquals(1, AsmetaTextDocumentService.wordLength("", 0));                    // past the end
    }

    @Test
    void findsTheWordUnderTheCursor() {
        String line = "\t\tif second(challengeMsg($s)) = self then";
        assertEquals("second", AsmetaTextDocumentService.wordAt(line, line.indexOf("second") + 2));   // middle
        assertEquals("challengeMsg", AsmetaTextDocumentService.wordAt(line, line.indexOf("challengeMsg"))); // start
        assertEquals("$s", AsmetaTextDocumentService.wordAt(line, line.indexOf("$s") + 2));          // end
        assertEquals("", AsmetaTextDocumentService.wordAt(line, line.indexOf("=") + 1));            // between words
    }
}
