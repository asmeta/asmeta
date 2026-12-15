package org.asmeta.vscode.server;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.asmeta.vscode.server.AsmetaSymbols.Symbol;
import org.asmeta.vscode.server.AsmetaValidator.Problem;
import org.asmeta.vscode.server.AsmetaValidator.Related;
import org.eclipse.lsp4j.CompletionItem;
import org.eclipse.lsp4j.CompletionItemKind;
import org.eclipse.lsp4j.CompletionItemLabelDetails;
import org.eclipse.lsp4j.CompletionList;
import org.eclipse.lsp4j.CompletionParams;
import org.eclipse.lsp4j.DefinitionParams;
import org.eclipse.lsp4j.Diagnostic;
import org.eclipse.lsp4j.Hover;
import org.eclipse.lsp4j.HoverParams;
import org.eclipse.lsp4j.Location;
import org.eclipse.lsp4j.LocationLink;
import org.eclipse.lsp4j.MarkupContent;
import org.eclipse.lsp4j.MarkupKind;
import org.eclipse.lsp4j.DiagnosticRelatedInformation;
import org.eclipse.lsp4j.DiagnosticSeverity;
import org.eclipse.lsp4j.DidChangeTextDocumentParams;
import org.eclipse.lsp4j.DidCloseTextDocumentParams;
import org.eclipse.lsp4j.DidOpenTextDocumentParams;
import org.eclipse.lsp4j.DidSaveTextDocumentParams;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.PublishDiagnosticsParams;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.TextDocumentContentChangeEvent;
import org.eclipse.lsp4j.jsonrpc.messages.Either;
import org.eclipse.lsp4j.services.LanguageClient;
import org.eclipse.lsp4j.services.TextDocumentService;

/** Validates a document when it is opened or saved, and answers completion, hover and definition. */
public class AsmetaTextDocumentService implements TextDocumentService {

    // One thread, in arrival order: validations (open, save) and the cleanup of close, so two parses
    // never overlap. Completion, hover and definition do not use it: they run on lsp4j's thread.
    private final ExecutorService queue = Executors.newSingleThreadExecutor();
    private LanguageClient client;

    // Built once: the keyword list only changes when the parser does.
    private static final List<CompletionItem> KEYWORD_ITEMS = AsmetaKeywords.fromParser().stream()
            .map(AsmetaTextDocumentService::keywordItem)
            .toList();

    // Names of the last version of each file that parsed without errors. While a file has an
    // error, its previous names are kept, so suggestions and hovers keep working as the user edits.
    // Written by the queue thread, read by the LSP thread: hence a concurrent map.
    private final Map<String, List<Symbol>> symbols = new ConcurrentHashMap<>();

    // The current text of each open file, as in the editor: it may not be saved yet. Keyed by
    // path, not URI: VS Code and Java write the same URI differently ("c%3A" vs "C:").
    private final Map<Path, String> openTexts = new ConcurrentHashMap<>();

    // URIs of the open files, as VS Code writes them: diagnostics must be published to these.
    private final Set<String> openUris = ConcurrentHashMap.newKeySet();

    void connect(LanguageClient client) {
        this.client = client;
    }

    void shutdown() {
        queue.shutdownNow();
    }

    @Override
    public void didOpen(DidOpenTextDocumentParams params) {
        String uri = params.getTextDocument().getUri();
        Path file = path(uri);
        if (file != null) openTexts.put(file, params.getTextDocument().getText());
        openUris.add(uri);
        validateLater(uri);
    }

    @Override
    public void didSave(DidSaveTextDocumentParams params) {
        // The saved file may be imported by other open files, directly or through other modules:
        // revalidating every open file keeps all their diagnostics up to date.
        openUris.forEach(this::validateLater);
    }

    @Override
    public void didClose(DidCloseTextDocumentParams params) {
        String uri = params.getTextDocument().getUri();
        Path file = path(uri);
        if (file != null) openTexts.remove(file);
        openUris.remove(uri);
        // Through the queue, so it runs after any validation of this file still pending.
        enqueue(() -> {
            symbols.remove(uri);
            publish(uri, List.of());   // clear the closed file's errors
        });
    }

    @Override
    public CompletableFuture<Either<List<CompletionItem>, CompletionList>> completion(CompletionParams params) {
        // VS Code filters the list by what has been typed, so the whole list is sent.
        List<CompletionItem> items = new ArrayList<>();
        symbols.getOrDefault(params.getTextDocument().getUri(), List.of())
                .forEach(symbol -> items.add(nameItem(symbol)));
        items.addAll(KEYWORD_ITEMS);
        return CompletableFuture.completedFuture(Either.forLeft(items));
    }

    @Override
    public CompletableFuture<Hover> hover(HoverParams params) {
        String uri = params.getTextDocument().getUri();
        Path file = path(uri);
        if (file == null) return CompletableFuture.completedFuture(null);

        // The word under the mouse, in the editor's text.
        int line = params.getPosition().getLine();
        String word = wordAt(lineText(file, line), params.getPosition().getCharacter());

        Hover hover = AsmetaSymbols.find(symbols.getOrDefault(uri, List.of()), word)
                .map(symbol -> {
                    MarkupContent content = new MarkupContent();
                    content.setKind(MarkupKind.MARKDOWN);
                    content.setValue(AsmetaSymbols.hoverText(symbol));
                    Hover h = new Hover();
                    h.setContents(Either.forRight(content));
                    return h;
                })
                .orElse(null);   // nothing to show: VS Code displays no hover
        return CompletableFuture.completedFuture(hover);
    }

    @Override
    public CompletableFuture<Either<List<? extends Location>, List<? extends LocationLink>>> definition(
            DefinitionParams params) {
        String uri = params.getTextDocument().getUri();
        Path file = path(uri);
        if (file == null) return CompletableFuture.completedFuture(Either.forLeft(List.of()));

        int line = params.getPosition().getLine();
        String word = wordAt(lineText(file, line), params.getPosition().getCharacter());

        // Which symbol the word is (from the model), then where it is declared (from the lexer).
        List<? extends Location> locations = AsmetaSymbols.find(symbols.getOrDefault(uri, List.of()), word)
                .filter(symbol -> symbol.file() != null)
                .flatMap(symbol -> AsmetaDeclarations.find(symbol.file(), text(symbol.file()), symbol.kind(), symbol.name()))
                .map(declaration -> location(declaration, word.length()))
                .stream()
                .toList();
        return CompletableFuture.completedFuture(Either.forLeft(locations));   // empty: nothing to go to
    }

    private static Location location(AsmetaDeclarations.Declaration declaration, int length) {
        int line = declaration.line() - 1;      // the lexer counts from 1, LSP from 0
        int start = declaration.column() - 1;
        Location location = new Location();
        location.setUri(declaration.file().toUri().toString());
        location.setRange(range(line, start, start + length));
        return location;
    }

    /** The identifier around character (letters, digits, '_' and the '$' of variables), or "". */
    static String wordAt(String lineText, int character) {
        int start = Math.min(character, lineText.length());
        int end = start;
        while (start > 0 && isWordChar(lineText.charAt(start - 1))) start--;
        while (end < lineText.length() && isWordChar(lineText.charAt(end))) end++;
        return lineText.substring(start, end);
    }

    private static boolean isWordChar(char c) {
        return Character.isLetterOrDigit(c) || c == '_' || c == '$';
    }

    private static CompletionItem nameItem(Symbol symbol) {
        CompletionItem item = new CompletionItem();
        item.setLabel(symbol.name());
        item.setKind(switch (symbol.kind()) {
            case DOMAIN -> CompletionItemKind.Class;
            case ENUM_CONSTANT -> CompletionItemKind.EnumMember;
            case FUNCTION -> CompletionItemKind.Function;
            case RULE -> CompletionItemKind.Method;
        });
        item.setDetail(symbol.detail());
        CompletionItemLabelDetails where = new CompletionItemLabelDetails();
        where.setDescription(symbol.module());   // shown on the right: which module declares it
        item.setLabelDetails(where);
        item.setSortText((symbol.local() ? "0" : "1") + symbol.name());   // the file's own names first
        return item;
    }

    private static CompletionItem keywordItem(String keyword) {
        CompletionItem item = new CompletionItem();
        item.setLabel(keyword);
        item.setKind(CompletionItemKind.Keyword);
        item.setSortText("2" + keyword);   // after the names
        return item;
    }

    @Override
    public void didChange(DidChangeTextDocumentParams params) {
        // Full sync: the last change holds the whole new text. Validation still waits for the save.
        Path file = path(params.getTextDocument().getUri());
        List<TextDocumentContentChangeEvent> changes = params.getContentChanges();
        if (file != null && !changes.isEmpty()) openTexts.put(file, changes.get(changes.size() - 1).getText());
    }

    /** The file of a "file:" URI, in the form used as key of openTexts; null for other schemes. */
    private static Path path(String uri) {
        URI parsed = URI.create(uri);
        if (!"file".equals(parsed.getScheme())) return null;   // e.g. unsaved "untitled:" documents
        try {
            return Path.of(parsed).toAbsolutePath().normalize();
        } catch (IllegalArgumentException e) {
            return null;   // e.g. a network URI this system cannot map to a path
        }
    }

    /** The editor's text of file if it is open, otherwise the saved file; "" if it cannot be read. */
    private String text(Path file) {
        String open = openTexts.get(file.toAbsolutePath().normalize());
        if (open != null) return open;
        try {
            return AsmetaFiles.read(file);
        } catch (IOException e) {
            return "";
        }
    }

    private void validateLater(String uri) {
        enqueue(() -> {
            Path file = path(uri);
            if (file == null) return;   // not a file on disk: nothing for the parser to read
            AsmetaValidator.Result result = AsmetaValidator.validate(file);
            if (result.ok()) {
                symbols.put(uri, result.symbols());
            }
            List<Diagnostic> diagnostics = result.problems().stream()
                    .map(problem -> toDiagnostic(file, problem))
                    .toList();
            publish(uri, diagnostics);
        });
    }

    /** Runs task on the queue. submit() would keep an exception in a Future nobody reads: log it. */
    private void enqueue(Runnable task) {
        queue.execute(() -> {
            try {
                task.run();
            } catch (Throwable e) {
                e.printStackTrace();   // stderr: shown in VS Code's Output panel
            }
        });
    }

    private void publish(String uri, List<Diagnostic> diagnostics) {
        if (client == null) return;
        PublishDiagnosticsParams params = new PublishDiagnosticsParams();
        params.setUri(uri);
        params.setDiagnostics(diagnostics);
        client.publishDiagnostics(params);
    }

    private Diagnostic toDiagnostic(Path file, Problem problem) {
        // The parser counts from 1; LSP counts from 0.
        int line = Math.max(problem.line() - 1, 0);
        int start = Math.max(problem.column() - 1, 0);
        String text = lineText(file, line);
        // On an import line the error is the module path ("../STDL/Lib"): underline all of it.
        int end = start + (text.matches("\\s*import\\s.*") ? pathLength(text, start) : wordLength(text, start));

        Diagnostic d = new Diagnostic();
        d.setRange(range(line, start, end));
        d.setMessage(problem.message());
        d.setSeverity(DiagnosticSeverity.Error);
        d.setSource("asmeta");

        // An error inside an imported module: link to where it really is, in that module.
        Related related = problem.related();
        if (related != null) {
            Location where = new Location();
            where.setUri(related.file().toUri().toString());
            where.setRange(range(related.line() - 1, related.column() - 1, related.column()));
            DiagnosticRelatedInformation info = new DiagnosticRelatedInformation();
            info.setLocation(where);
            info.setMessage("error inside the imported module");
            d.setRelatedInformation(List.of(info));
        }
        return d;
    }

    /** Length of the word starting at column, so the whole token is underlined; at least 1. */
    static int wordLength(String lineText, int column) {
        int end = column;
        while (end < lineText.length()
                && (Character.isLetterOrDigit(lineText.charAt(end)) || lineText.charAt(end) == '_')) {
            end++;
        }
        return Math.max(end - column, 1);
    }

    /** Length of the text from column to the next blank (an import path); at least 1. */
    static int pathLength(String lineText, int column) {
        int end = column;
        while (end < lineText.length() && !Character.isWhitespace(lineText.charAt(end))) end++;
        return Math.max(end - column, 1);
    }

    private String lineText(Path file, int line) {
        List<String> lines = text(file).lines().toList();
        return line < lines.size() ? lines.get(line) : "";
    }

    private static Range range(int line, int start, int end) {
        Position from = new Position();
        from.setLine(line);
        from.setCharacter(start);
        Position to = new Position();
        to.setLine(line);
        to.setCharacter(end);
        Range r = new Range();
        r.setStart(from);
        r.setEnd(to);
        return r;
    }
}
