package org.asmeta.vscode.server;

import static org.junit.jupiter.api.Assertions.*;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import org.eclipse.lsp4j.CompletionItem;
import org.eclipse.lsp4j.CompletionParams;
import org.eclipse.lsp4j.DefinitionParams;
import org.eclipse.lsp4j.Diagnostic;
import org.eclipse.lsp4j.DiagnosticRelatedInformation;
import org.eclipse.lsp4j.DidChangeTextDocumentParams;
import org.eclipse.lsp4j.DidCloseTextDocumentParams;
import org.eclipse.lsp4j.DidOpenTextDocumentParams;
import org.eclipse.lsp4j.DidSaveTextDocumentParams;
import org.eclipse.lsp4j.Hover;
import org.eclipse.lsp4j.HoverParams;
import org.eclipse.lsp4j.Location;
import org.eclipse.lsp4j.MessageActionItem;
import org.eclipse.lsp4j.MessageParams;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.PublishDiagnosticsParams;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.ShowMessageRequestParams;
import org.eclipse.lsp4j.TextDocumentContentChangeEvent;
import org.eclipse.lsp4j.TextDocumentIdentifier;
import org.eclipse.lsp4j.TextDocumentItem;
import org.eclipse.lsp4j.VersionedTextDocumentIdentifier;
import org.eclipse.lsp4j.services.LanguageClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AsmetaTextDocumentServiceTest {

    // ---- The service, driven the way VS Code drives it ----

    private final FakeClient client = new FakeClient();
    private final AsmetaTextDocumentService service = new AsmetaTextDocumentService();

    @BeforeEach
    void connect() {
        service.connect(client);
    }

    @AfterEach
    void stop() {
        service.shutdown();
    }

    // Valid.asm (LSP counts lines and characters from 0):
    //  4 |	controlled st: State      <- st declared at line 4, character 12
    //  8 |		st := BUSY            <- a use of st, at line 8, character 2
    @Test
    void openedFileIsValidatedAndHovered() throws Exception {
        Path file = model("Valid");
        open(file);
        assertEquals(List.of(), client.next().getDiagnostics());
        assertTrue(hoverAt(file, 8, 3).contains("controlled st: State"));
    }

    @Test
    void hoverReadsTheUnsavedText() throws Exception {
        Path file = model("Valid");
        open(file);
        client.next();
        // Two lines added at the top and not saved: st moves from line 8 to line 10.
        service.didChange(new DidChangeTextDocumentParams(new VersionedTextDocumentIdentifier(uri(file), 2),
                List.of(new TextDocumentContentChangeEvent("\n\n" + Files.readString(file)))));
        assertTrue(hoverAt(file, 10, 3).contains("controlled st: State"));
    }

    @Test
    void definitionGoesToTheDeclaration() throws Exception {
        Path file = model("Valid");
        open(file);
        client.next();
        List<? extends Location> locations = service.definition(
                new DefinitionParams(id(file), new Position(8, 3))).get().getLeft();
        assertEquals(1, locations.size());
        assertEquals(file, Path.of(URI.create(locations.get(0).getUri())));
        assertEquals(new Position(4, 12), locations.get(0).getRange().getStart());
    }

    @Test
    void completionOffersNamesAndKeywords() throws Exception {
        Path file = model("Valid");
        open(file);
        client.next();
        List<CompletionItem> items = service.completion(
                new CompletionParams(id(file), new Position(8, 2))).get().getLeft();
        Set<String> labels = new HashSet<>();
        items.forEach(item -> labels.add(item.getLabel()));
        assertTrue(labels.contains("st"), "a name declared in the file");
        assertTrue(labels.contains("if"), "a keyword");
    }

    @Test
    void closingAFileClearsItsErrors() throws Exception {
        Path file = model("Syntax");
        open(file);
        assertEquals(1, client.next().getDiagnostics().size());
        service.didClose(new DidCloseTextDocumentParams(id(file)));
        PublishDiagnosticsParams cleared = client.next();
        assertEquals(uri(file), cleared.getUri());
        assertEquals(List.of(), cleared.getDiagnostics());
    }

    @Test
    void savingRevalidatesEveryOpenFile() throws Exception {
        Path valid = model("Valid");
        Path syntax = model("Syntax");
        open(valid);
        open(syntax);
        client.next();
        client.next();
        // Only Valid is saved, but Syntax could import it: both are validated again.
        service.didSave(new DidSaveTextDocumentParams(id(valid)));
        Set<String> revalidated = Set.of(client.next().getUri(), client.next().getUri());
        assertEquals(Set.of(uri(valid), uri(syntax)), revalidated);
    }

    @Test
    void diagnosticUnderlinesTheImportAndLinksToTheModule() throws Exception {
        // ImportsBroken.asm, line 3: "import sub/BrokenLib"; BrokenLib.asm has a stray endpar at 9:3.
        open(model("ImportsBroken"));
        Diagnostic d = client.next().getDiagnostics().get(0);
        assertEquals(new Range(new Position(2, 7), new Position(2, 20)), d.getRange());   // the whole "sub/BrokenLib"
        DiagnosticRelatedInformation related = d.getRelatedInformation().get(0);
        assertTrue(related.getLocation().getUri().endsWith("sub/BrokenLib.asm"), related.getLocation().getUri());
        assertEquals(new Position(8, 2), related.getLocation().getRange().getStart());     // 9:3, counted from 0
    }

    @Test
    void namesOfTheLastValidVersionStayWhileTheFileHasErrors(@TempDir Path dir) throws Exception {
        // Line 4 (from 0): "\tmain rule r_main = n := 1", with n at character 20.
        String valid = "asm Keep\nsignature:\n\tcontrolled n: Integer\ndefinitions:\n\tmain rule r_main = n := 1\n";
        Path file = Files.writeString(dir.resolve("Keep.asm"), valid);
        service.didOpen(new DidOpenTextDocumentParams(new TextDocumentItem(uri(file), "asmetal", 1, valid)));
        assertEquals(List.of(), client.next().getDiagnostics());

        // The user adds a syntax error and saves.
        String broken = valid + "\tendpar\n";
        Files.writeString(file, broken);
        service.didChange(new DidChangeTextDocumentParams(new VersionedTextDocumentIdentifier(uri(file), 2),
                List.of(new TextDocumentContentChangeEvent(broken))));
        service.didSave(new DidSaveTextDocumentParams(id(file)));
        assertEquals(1, client.next().getDiagnostics().size());

        // Hover and completion still know n, from the version before the error.
        assertTrue(hoverAt(file, 4, 20).contains("controlled n: Integer"));
        List<CompletionItem> items = service.completion(new CompletionParams(id(file), new Position(4, 20))).get().getLeft();
        assertTrue(items.stream().anyMatch(item -> item.getLabel().equals("n")));
    }

    private static Path model(String name) throws Exception {
        return Path.of(AsmetaTextDocumentServiceTest.class.getResource("/models/cases/" + name + ".asm").toURI());
    }

    private static String uri(Path file) {
        return file.toUri().toString();
    }

    private static TextDocumentIdentifier id(Path file) {
        return new TextDocumentIdentifier(uri(file));
    }

    private void open(Path file) throws Exception {
        service.didOpen(new DidOpenTextDocumentParams(
                new TextDocumentItem(uri(file), "asmetal", 1, Files.readString(file))));
    }

    /** The hover text at a position, or null if there is none. */
    private String hoverAt(Path file, int line, int character) throws Exception {
        Hover hover = service.hover(new HoverParams(id(file), new Position(line, character))).get();
        return hover == null ? null : hover.getContents().getRight().getValue();
    }

    /** Stands in for VS Code: keeps the diagnostics the server publishes. */
    private static class FakeClient implements LanguageClient {
        private final BlockingQueue<PublishDiagnosticsParams> published = new LinkedBlockingQueue<>();

        @Override
        public void publishDiagnostics(PublishDiagnosticsParams params) {
            published.add(params);
        }

        /** The next diagnostics published. Validation runs on another thread, so wait for them. */
        PublishDiagnosticsParams next() throws InterruptedException {
            PublishDiagnosticsParams params = published.poll(10, TimeUnit.SECONDS);
            assertNotNull(params, "no diagnostics published within 10 s");
            return params;
        }

        @Override
        public void telemetryEvent(Object object) {}

        @Override
        public void showMessage(MessageParams params) {}

        @Override
        public CompletableFuture<MessageActionItem> showMessageRequest(ShowMessageRequestParams params) {
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public void logMessage(MessageParams params) {}
    }
}
