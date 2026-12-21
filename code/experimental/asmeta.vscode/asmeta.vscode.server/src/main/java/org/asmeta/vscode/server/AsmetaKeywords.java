package org.asmeta.vscode.server;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.asmeta.parser.ASMParserConstants;
import org.asmeta.parser.ASMParserTokenManager;
import org.asmeta.parser.JavaCharStream;
import org.asmeta.parser.Token;
import org.asmeta.parser.TokenMgrError;

/** The AsmetaL keywords, read from the token table that JavaCC generates inside the parser. */
public final class AsmetaKeywords {

    // Word tokens that are not keywords: "i" is the imaginary part of complex numbers.
    private static final Set<String> NOT_KEYWORDS = Set.of("i");

    private AsmetaKeywords() {}

    /**
     * JavaCC lists every token in ASMParserConstants.tokenImage, at the index of its kind: fixed
     * words as "\"rule\"", symbols as "\":=\"" and patterns as "<ID_DOMAIN>". The keywords are the
     * quoted words, plus the words of tokens with several spellings, which are listed by name.
     */
    public static List<String> fromParser() {
        String[] images = ASMParserConstants.tokenImage;
        List<String> words = new ArrayList<>();
        for (int kind = 0; kind < images.length; kind++) {
            String image = images[kind];
            if (image.matches("\"[A-Za-z_]+\"")) words.add(image.substring(1, image.length() - 1));
            else if (image.matches("<[A-Za-z_]+>")) words.addAll(spellings(image.substring(1, image.length() - 1), kind));
        }
        return words.stream()
                .filter(word -> !NOT_KEYWORDS.contains(word))
                .distinct()
                .sorted()
                .toList();
    }

    /**
     * The words of a token listed by name, such as < CTLSPEC : "CTLSPEC" | "ctlspec" >: the name
     * as written and in lower case, kept if the lexer reads them as that very token. A pattern
     * token can also read its own name ("ID_ENUM" is an ID_ENUM), but, unlike a fixed word, it
     * reads a longer word too ("ID_ENUM_"): that is how patterns are left out.
     */
    private static List<String> spellings(String name, int kind) {
        List<String> found = new ArrayList<>();
        // distinct(): a name already in lower case gives the same candidate twice.
        for (String candidate : List.of(name, name.toLowerCase()).stream().distinct().toList()) {
            if (reads(candidate, kind) && !reads(candidate + "_", kind)) found.add(candidate);
        }
        return found;
    }

    /** Whether the lexer reads the whole of text as one token of this kind. */
    private static boolean reads(String text, int kind) {
        try {
            Token t = new ASMParserTokenManager(new JavaCharStream(new StringReader(text))).getNextToken();
            return t.kind == kind && t.image.equals(text);
        } catch (TokenMgrError e) {
            return false;
        }
    }
}
