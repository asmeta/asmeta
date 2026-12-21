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

    /**
     * A problem found by the parser. Line and column are 1-based, as the parser reports them.
     * related is null unless the error is inside an imported module.
     */
    public record Problem(int line, int column, String message, Related related) {}

    /** Where, inside an imported module, the error really is. Line and column are 1-based. */
    public record Related(Path file, int line, int column) {}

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
    // Import errors name the module file: "File X has errors when importing /path/Lib.asm:...".
    private static final Pattern IMPORTED_FILE = Pattern.compile("has errors when importing (.+?\\.asm):");
    // The same, as a prefix to drop from the message: once per level of a chain of imports, and with
    // "null" instead of the file when the module was not found.
    private static final Pattern IMPORT_PREFIX =
            Pattern.compile("File \\S+ has errors when importing (.+?\\.asm|null):\\s*(?:Error:\\s*)?");
    // What the parser says when an imported file does not exist: "import not found in /dir module name ../Lib".
    private static final Pattern IMPORT_NOT_FOUND = Pattern.compile("import not found in .*? module name (\\S+)");
    // Lexical errors give the character code: Encountered: '35' (35),
    private static final Pattern LEXICAL_CHAR = Pattern.compile("Encountered: '(\\d+)' \\(\\d+\\),?");

    // The parser keeps static state, so two parses must never overlap. The service's queue already
    // runs them one at a time; this lock keeps validate() safe for any other caller, such as tests.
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
        return new Problem(position[0], position[1], clean(raw), related(raw));
    }

    /**
     * Where to underline the error in the parsed file. In a syntax error of the file itself, JavaCC's
     * position is the accurate one; the appended one may point at the token before. But when the error
     * is inside an imported module, JavaCC's position belongs to that module: in the parsed file the
     * error is the import, which is the appended position.
     */
    static int[] position(String raw) {
        Matcher javacc = JAVACC_POSITION.matcher(raw);
        if (!isImportError(raw) && javacc.find()) {
            return new int[] { Integer.parseInt(javacc.group(1)), Integer.parseInt(javacc.group(2)) };
        }
        Matcher appended = APPENDED_POSITION.matcher(raw);
        int[] last = null;
        while (appended.find()) last = new int[] { Integer.parseInt(appended.group(1)), Integer.parseInt(appended.group(2)) };
        return last != null ? last : new int[] { 1, 1 };   // no position: first line of the file
    }

    /** Removes positions and internal details, which the editor shows in other ways. */
    static String clean(String raw) {
        String s = raw;
        s = APPENDED_POSITION.matcher(s).replaceAll("");

        // "File Main has errors when importing /long/path/Lib.asm:..." -> "Error in imported module Lib.asm: ...",
        // naming the last module of the chain: the one where the error is.
        String module = null;
        Matcher prefix = IMPORT_PREFIX.matcher(s);
        while (prefix.find()) {
            if (!prefix.group(1).equals("null")) module = Path.of(prefix.group(1)).getFileName().toString();
        }
        s = prefix.replaceAll("");
        s = IMPORT_NOT_FOUND.matcher(s).replaceAll(m -> Matcher.quoteReplacement("Import not found: " + m.group(1)));

        s = INTERNAL_OBJECT.matcher(s).replaceAll("");
        s = ENCOUNTERED_TOKEN.matcher(s).replaceAll(m -> Matcher.quoteReplacement("Unexpected \"" + m.group(2) + "\""));
        // The other two echoes of JavaCC: the end of the file, and a token with no text.
        s = s.replace("Encountered \"<EOF>\"", "Unexpected end of file");
        s = s.replace("Encountered \"\"", "Unexpected token");
        // A string or char literal still open at the end of the file.
        s = s.replaceAll("Encountered: <EOF> after prefix \"(?:[^\"\\\\]|\\\\.)*\"", "Unexpected end of file inside a string or character literal");
        s = LEXICAL_CHAR.matcher(s).replaceAll(m -> Matcher.quoteReplacement(
                "Unexpected character '" + (char) Integer.parseInt(m.group(1)) + "'"));
        // In an import error, JavaCC's position is in the imported module: keep it in the message.
        if (!isImportError(raw)) s = JAVACC_POSITION.matcher(s).replaceAll("");
        s = s.replaceFirst("^Error:\\s*", "");
        s = s.replaceAll("\\s+", " ")             // the parser spreads messages over several lines
             .replaceAll("\\[[\\s,]*\\]", "")      // brackets left empty by removed objects
             .replaceAll("\\s+([.,:])(?=\\s|$)", "$1")
             .replaceAll("\\s{2,}", " ")
             .trim();
        return module == null ? s : "Error in imported module " + module + ": " + s;
    }

    /**
     * The module file and JavaCC's position inside it, when the error comes from an import. In a chain
     * (Main imports A, A imports B) the position is in the last module named, so that is the file.
     */
    static Related related(String raw) {
        if (!isImportError(raw)) return null;
        Matcher file = IMPORTED_FILE.matcher(raw);
        String last = null;
        while (file.find()) last = file.group(1);
        Matcher at = JAVACC_POSITION.matcher(raw);
        if (last == null || !at.find()) return null;   // e.g. "import not found": no file, no position
        return new Related(Path.of(last), Integer.parseInt(at.group(1)), Integer.parseInt(at.group(2)));
    }

    /** The parser reports errors found in an imported module as "File X has errors when importing ...". */
    private static boolean isImportError(String raw) {
        return raw.contains("has errors when importing");
    }
}
