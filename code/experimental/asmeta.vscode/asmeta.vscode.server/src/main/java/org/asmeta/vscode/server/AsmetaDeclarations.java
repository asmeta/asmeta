package org.asmeta.vscode.server;

import java.io.IOException;
import java.io.StringReader;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.asmeta.parser.ASMParserConstants;
import org.asmeta.parser.ASMParserTokenManager;
import org.asmeta.parser.JavaCharStream;
import org.asmeta.parser.Token;
import org.asmeta.parser.TokenMgrError;
import org.asmeta.vscode.server.AsmetaSymbols.Kind;

/**
 * Finds where a name is declared. The parser's model has no source positions, so the
 * file is read with the parser's own lexer, which gives the line and column of every
 * token and works even when the file does not parse.
 */
public final class AsmetaDeclarations {

    /** A position in a file. Line and column are 1-based, as the lexer reports them. */
    public record Declaration(Path file, int line, int column) {}

    // Keywords that come right before a function name in a declaration: "controlled f: ...".
    private static final Set<String> FUNCTION_KINDS =
            Set.of("static", "dynamic", "monitored", "controlled", "shared", "out", "local", "derived");

    private AsmetaDeclarations() {}

    /** Where name, of the given kind, is declared in file (as saved on disk); empty if it is not found. */
    public static Optional<Declaration> find(Path file, Kind kind, String name) {
        try {
            return find(file, AsmetaFiles.read(file), kind, name);
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    /** The same, reading text as the contents of file: the editor's text may not be saved yet. */
    public static Optional<Declaration> find(Path file, String text, Kind kind, String name) {
        List<Token> tokens = tokens(text);
        boolean inEnum = false;   // between the braces of "enum domain X = { A | B }"
        for (int i = 0; i < tokens.size(); i++) {
            Token t = tokens.get(i);
            String previous = i > 0 ? tokens.get(i - 1).image : "";
            String next = i + 1 < tokens.size() ? tokens.get(i + 1).image : "";

            if (t.image.equals("{") && i >= 4 && tokens.get(i - 4).image.equals("enum")) inEnum = true;
            if (t.image.equals("}")) inEnum = false;
            if (!t.image.equals(name)) continue;

            boolean declared = switch (kind) {
                case FUNCTION -> FUNCTION_KINDS.contains(previous) && next.equals(":");
                case DOMAIN -> previous.equals("domain") || previous.equals("anydomain");
                case RULE -> previous.equals("rule");
                case ENUM_CONSTANT -> inEnum;
            };
            if (declared) return Optional.of(new Declaration(file, t.beginLine, t.beginColumn));
        }
        return Optional.empty();
    }

    /** All the tokens of text, read with the parser's lexer. Comments are not tokens. */
    static List<Token> tokens(String text) {
        List<Token> tokens = new ArrayList<>();
        try {
            JavaCharStream stream = new JavaCharStream(new StringReader(text));
            stream.setTabSize(1);   // a tab is one column, as in VS Code (also the parser's default; set to be explicit)
            ASMParserTokenManager lexer = new ASMParserTokenManager(stream);
            for (Token t = lexer.getNextToken(); t.kind != ASMParserConstants.EOF; t = lexer.getNextToken()) {
                tokens.add(t);
            }
        } catch (TokenMgrError e) {
            // An invalid character: use the tokens read so far.
        }
        return tokens;
    }
}
