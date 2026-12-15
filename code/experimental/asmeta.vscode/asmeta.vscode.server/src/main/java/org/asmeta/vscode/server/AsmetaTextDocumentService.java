package org.asmeta.vscode.server;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.asmeta.vscode.server.AsmetaValidator.Problem;
import org.eclipse.lsp4j.CompletionItem;
import org.eclipse.lsp4j.CompletionItemKind;
import org.eclipse.lsp4j.CompletionList;
import org.eclipse.lsp4j.CompletionParams;
import org.eclipse.lsp4j.Diagnostic;
import org.eclipse.lsp4j.DiagnosticSeverity;
import org.eclipse.lsp4j.DidChangeTextDocumentParams;
import org.eclipse.lsp4j.DidCloseTextDocumentParams;
import org.eclipse.lsp4j.DidOpenTextDocumentParams;
import org.eclipse.lsp4j.DidSaveTextDocumentParams;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.PublishDiagnosticsParams;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.jsonrpc.messages.Either;
import org.eclipse.lsp4j.services.LanguageClient;
import org.eclipse.lsp4j.services.TextDocumentService;

/** Validates a document when it is opened or saved and publishes the result as diagnostics. */
public class AsmetaTextDocumentService implements TextDocumentService {

    // One thread: requests are handled in order, never two parses at once.
    private final ExecutorService queue = Executors.newSingleThreadExecutor();
    private LanguageClient client;

    // Built once: the keyword list only changes when the parser does.
    private static final List<CompletionItem> KEYWORD_ITEMS = AsmetaKeywords.fromParser().stream()
            .map(AsmetaTextDocumentService::keywordItem)
            .toList();

    void connect(LanguageClient client) {
        this.client = client;
    }

    void shutdown() {
        queue.shutdownNow();
    }

    @Override
    public void didOpen(DidOpenTextDocumentParams params) {
        validateLater(params.getTextDocument().getUri());
    }

    @Override
    public void didSave(DidSaveTextDocumentParams params) {
        validateLater(params.getTextDocument().getUri());
    }

    @Override
    public void didClose(DidCloseTextDocumentParams params) {
        publish(params.getTextDocument().getUri(), List.of());   // clear the closed file's errors
    }

    @Override
    public CompletableFuture<Either<List<CompletionItem>, CompletionList>> completion(CompletionParams params) {
        // VS Code filters the list by what has been typed, so the whole list is sent.
        return CompletableFuture.completedFuture(Either.forLeft(KEYWORD_ITEMS));
    }

    private static CompletionItem keywordItem(String keyword) {
        CompletionItem item = new CompletionItem();
        item.setLabel(keyword);
        item.setKind(CompletionItemKind.Keyword);
        return item;
    }

    @Override
    public void didChange(DidChangeTextDocumentParams params) {
        // Not used: the parser needs the file on disk, so validation happens on save.
    }

    private void validateLater(String uri) {
        queue.submit(() -> {
            URI parsed = URI.create(uri);
            if (!"file".equals(parsed.getScheme())) return;   // e.g. unsaved "untitled:" documents
            Path file = Path.of(parsed);
            List<Diagnostic> diagnostics = AsmetaValidator.validate(file).stream()
                    .map(problem -> toDiagnostic(file, problem))
                    .toList();
            publish(uri, diagnostics);
        });
    }

    private void publish(String uri, List<Diagnostic> diagnostics) {
        if (client == null) return;
        PublishDiagnosticsParams params = new PublishDiagnosticsParams();
        params.setUri(uri);
        params.setDiagnostics(diagnostics);
        client.publishDiagnostics(params);
    }

    private static Diagnostic toDiagnostic(Path file, Problem problem) {
        // The parser counts from 1; LSP counts from 0.
        int line = Math.max(problem.line() - 1, 0);
        int start = Math.max(problem.column() - 1, 0);
        int end = start + wordLength(lineText(file, line), start);

        Diagnostic d = new Diagnostic();
        d.setRange(range(line, start, end));
        d.setMessage(problem.message());
        d.setSeverity(DiagnosticSeverity.Error);
        d.setSource("asmeta");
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

    private static String lineText(Path file, int line) {
        try {
            List<String> lines = Files.readAllLines(file);
            return line < lines.size() ? lines.get(line) : "";
        } catch (IOException e) {
            return "";
        }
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
