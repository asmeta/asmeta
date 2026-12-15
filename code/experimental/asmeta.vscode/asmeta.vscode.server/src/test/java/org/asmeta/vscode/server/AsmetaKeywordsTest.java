package org.asmeta.vscode.server;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.Test;

class AsmetaKeywordsTest {

    private final List<String> keywords = AsmetaKeywords.fromParser();

    @Test
    void containsTheParserKeywords() {
        assertTrue(keywords.containsAll(List.of("asm", "signature", "rule", "par", "endpar", "forall", "Seq")));
    }

    @Test
    void leavesOutSymbolsPatternsAndTheImaginaryUnit() {
        assertFalse(keywords.contains(":="));          // symbol
        assertFalse(keywords.contains("<ID_DOMAIN>")); // pattern
        assertFalse(keywords.contains("i"));           // part of complex numbers
    }
}
