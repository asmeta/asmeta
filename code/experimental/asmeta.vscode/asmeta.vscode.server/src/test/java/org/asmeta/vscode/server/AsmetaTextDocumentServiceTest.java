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
}
