package org.asmeta.vscode.server;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.asmeta.parser.ASMParser;
import org.asmeta.vscode.server.AsmetaSymbols.Symbol;

/**
 * Runs the ASMETA reference parser on a file and turns its failure, if any,
 * into a problem with a position and a readable message.
 */
public final class AsmetaValidator {

    /** A problem found by the parser. Line and column are 1-based, as the parser reports them. */
    public record Problem(int line, int column, String message) {}

    /** The result of a parse: its problems and, if there are none, the names it declares. */
    public record Result(List<Problem> problems, List<Symbol> symbols) {
        public boolean ok() { return problems.isEmpty(); }
    }

    // Position written by JavaCC itself: "... at line 10, column 3." (ParseException and TokenMgrError).
    private static final Pattern JAVACC_POSITION = Pattern.compile("at line (\\d+), column (\\d+)");
    // Position appended by ASMParser.setUpReadAsm: "... Line: 9 column: 9".
    private static final Pattern APPENDED_POSITION = Pattern.compile("\\s*Line: (\\d+) column: (\\d+)");
    // toString() of internal model objects, e.g. "asmeta...MacroDeclarationImpl@434a63ab (name: r_main) (arity: null)".
    private static final Pattern INTERNAL_OBJECT = Pattern.compile("[\\w.]+Impl@[0-9a-f]+(?:\\s*\\([^)]*\\))*");
    // JavaCC's token echo: Encountered " "endpar" "endpar"" -> the token text is the second quoted part.
    private static final Pattern ENCOUNTERED_TOKEN = Pattern.compile("Encountered \" ?\"?([^\"]*)\"? \"([^\"]*)\"\"");
    // Lexical errors give the character code: Encountered: '35' (35),
    private static final Pattern LEXICAL_CHAR = Pattern.compile("Encountered: '(\\d+)' \\(\\d+\\),?");

    // The parser keeps static state, so only one file can be parsed at a time.
    private static final Object PARSER_LOCK = new Object();

    private AsmetaValidator() {}

    /** Parses the file and returns its problem, or the names it declares if the parser accepts it. */
    public static Result validate(Path file) {
        synchronized (PARSER_LOCK) {
            try {
                var model = ASMParser.setUpReadAsm(file.toFile());
                // Read the names now: the next parse resets the parser's static state.
                return new Result(List.of(), AsmetaSymbols.from(model, file));
            } catch (Throwable e) {   // TokenMgrError is an Error, not an Exception
                return new Result(List.of(toProblem(e)), List.of());
            }
        }
    }

    /** Builds a problem from a parser failure. Independent of the parser, so it can be tested on messages alone. */
    public static Problem toProblem(Throwable e) {
        String raw = Optional.ofNullable(e.getMessage()).orElse(e.getClass().getSimpleName());
        int[] position = position(raw);
        return new Problem(position[0], position[1], clean(raw));
    }

    /** JavaCC's own position is the accurate one; the appended one may point at the previous token. */
    static int[] position(String raw) {
        Matcher javacc = JAVACC_POSITION.matcher(raw);
        if (javacc.find()) return new int[] { Integer.parseInt(javacc.group(1)), Integer.parseInt(javacc.group(2)) };
        Matcher appended = APPENDED_POSITION.matcher(raw);
        int[] last = null;
        while (appended.find()) last = new int[] { Integer.parseInt(appended.group(1)), Integer.parseInt(appended.group(2)) };
        return last != null ? last : new int[] { 1, 1 };   // no position: first line of the file
    }

    /** Removes positions and internal details, which the editor shows in other ways. */
    static String clean(String raw) {
        String s = raw;
        s = APPENDED_POSITION.matcher(s).replaceAll("");
        s = INTERNAL_OBJECT.matcher(s).replaceAll("");
        s = ENCOUNTERED_TOKEN.matcher(s).replaceAll(m -> Matcher.quoteReplacement("Unexpected \"" + m.group(2) + "\""));
        s = LEXICAL_CHAR.matcher(s).replaceAll(m -> Matcher.quoteReplacement(
                "Unexpected character '" + (char) Integer.parseInt(m.group(1)) + "'"));
        s = JAVACC_POSITION.matcher(s).replaceAll("");
        s = s.replaceFirst("^Error:\\s*", "");
        s = s.replaceAll("\\s+", " ")             // the parser spreads messages over several lines
             .replaceAll("\\[[\\s,]*\\]", "")      // brackets left empty by removed objects
             .replaceAll("\\s+([.,:])(?=\\s|$)", "$1")
             .replaceAll("\\s{2,}", " ")
             .trim();
        return s;
    }
}
