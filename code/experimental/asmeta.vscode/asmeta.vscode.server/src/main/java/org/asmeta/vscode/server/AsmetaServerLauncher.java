package org.asmeta.vscode.server;

import java.io.InputStream;
import java.io.PrintStream;

import org.eclipse.lsp4j.jsonrpc.Launcher;
import org.eclipse.lsp4j.launch.LSPLauncher;
import org.eclipse.lsp4j.services.LanguageClient;

/** Entry point: speaks LSP over stdin/stdout. */
public final class AsmetaServerLauncher {

    public static void main(String[] args) throws Exception {
        // stdout carries the protocol. Keep it for LSP and send any other print to stderr,
        // so that nothing written by the parser can corrupt the messages.
        PrintStream protocolOut = System.out;
        InputStream protocolIn = System.in;
        System.setOut(System.err);

        AsmetaLanguageServer server = new AsmetaLanguageServer();
        Launcher<LanguageClient> launcher = LSPLauncher.createServerLauncher(server, protocolIn, protocolOut);
        server.connect(launcher.getRemoteProxy());
        launcher.startListening().get();   // returns when the client closes the connection
        // Threads still alive (like the validation queue) would otherwise keep the JVM running.
        System.exit(0);
    }
}
