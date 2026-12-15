package org.asmeta.vscode.server;

import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import org.asmeta.parser.ASMParserConstants;

/** The AsmetaL keywords, read from the token table that JavaCC generates inside the parser. */
public final class AsmetaKeywords {

    // Word tokens that are not keywords: "i" is the imaginary part of complex numbers.
    private static final Set<String> NOT_KEYWORDS = Set.of("i");

    private AsmetaKeywords() {}

    /**
     * JavaCC lists every token in ASMParserConstants.tokenImage: fixed words as "\"rule\"",
     * symbols as "\":=\"" and patterns as "<ID_DOMAIN>". The keywords are the quoted words.
     */
    public static List<String> fromParser() {
        return Stream.of(ASMParserConstants.tokenImage)
                .filter(image -> image.matches("\"[A-Za-z_]+\""))
                .map(image -> image.substring(1, image.length() - 1))
                .filter(word -> !NOT_KEYWORDS.contains(word))
                .distinct()
                .sorted()
                .toList();
    }
}
