package org.asmeta.vscode.server;

import java.util.concurrent.CompletableFuture;

import org.eclipse.lsp4j.CompletionOptions;
import org.eclipse.lsp4j.DidChangeConfigurationParams;
import org.eclipse.lsp4j.DidChangeWatchedFilesParams;
import org.eclipse.lsp4j.InitializeParams;
import org.eclipse.lsp4j.InitializeResult;
import org.eclipse.lsp4j.ServerCapabilities;
import org.eclipse.lsp4j.ServerInfo;
import org.eclipse.lsp4j.TextDocumentSyncKind;
import org.eclipse.lsp4j.TextDocumentSyncOptions;
import org.eclipse.lsp4j.jsonrpc.messages.Either;
import org.eclipse.lsp4j.services.LanguageClient;
import org.eclipse.lsp4j.services.LanguageClientAware;
import org.eclipse.lsp4j.services.LanguageServer;
import org.eclipse.lsp4j.services.TextDocumentService;
import org.eclipse.lsp4j.services.WorkspaceService;

/** The server: announces what it supports and hands document events to the text document service. */
public class AsmetaLanguageServer implements LanguageServer, LanguageClientAware {

    private final AsmetaTextDocumentService documents = new AsmetaTextDocumentService();

    // Workspace events (settings, files changed outside the editor) are not used yet.
    private final WorkspaceService workspace = new WorkspaceService() {
        @Override public void didChangeConfiguration(DidChangeConfigurationParams params) {}
        @Override public void didChangeWatchedFiles(DidChangeWatchedFilesParams params) {}
    };

    // Set by the shutdown request and read by the exit notification, which lsp4j may handle on other threads.
    private volatile boolean shutdownReceived = false;

    @Override
    public void connect(LanguageClient client) {
        documents.connect(client);
    }

    @Override
    public CompletableFuture<InitializeResult> initialize(InitializeParams params) {
        // Validation reads the saved file (the parser needs it on disk), so it runs on open and save.
        // The full text is also received on every edit, so hover and definition see what is on screen.
        TextDocumentSyncOptions sync = new TextDocumentSyncOptions();
        sync.setOpenClose(true);
        sync.setChange(TextDocumentSyncKind.Full);
        sync.setSave(Either.forLeft(true));

        ServerCapabilities capabilities = new ServerCapabilities();
        capabilities.setTextDocumentSync(sync);
        capabilities.setCompletionProvider(new CompletionOptions());   // suggestions while typing
        capabilities.setHoverProvider(Either.forLeft(true));            // declaration under the mouse
        capabilities.setDefinitionProvider(Either.forLeft(true));       // Ctrl+click: go to the declaration

        InitializeResult result = new InitializeResult();
        result.setCapabilities(capabilities);
        result.setServerInfo(new ServerInfo("ASMETA language server"));   // no version: the pom.xml has it
        return CompletableFuture.completedFuture(result);
    }

    @Override
    public CompletableFuture<Object> shutdown() {
        shutdownReceived = true;
        documents.shutdown();
        return CompletableFuture.completedFuture(null);
    }

    @Override
    public void exit() {
        System.exit(shutdownReceived ? 0 : 1);   // the protocol: 1 when exit comes without shutdown
    }

    @Override
    public TextDocumentService getTextDocumentService() {
        return documents;
    }

    @Override
    public WorkspaceService getWorkspaceService() {
        return workspace;
    }
}
