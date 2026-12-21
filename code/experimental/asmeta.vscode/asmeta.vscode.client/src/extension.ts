import * as fs from 'node:fs';
import * as path from 'node:path';
import { ExtensionContext, window, workspace } from 'vscode';
import { LanguageClient, LanguageClientOptions, ServerOptions } from 'vscode-languageclient/node';

let client: LanguageClient | undefined;

export async function activate(context: ExtensionContext): Promise<void> {
    const jar = context.asAbsolutePath(path.join('server', 'asmeta-server.jar'));
    if (!fs.existsSync(jar)) {
        window.showErrorMessage(`AsmetaL: language server not found at ${jar}.`);
        return;
    }

    // The server is a Java program: the extension starts it and talks to it over stdin/stdout.
    const serverOptions: ServerOptions = { command: findJava(), args: ['-jar', jar] };
    const clientOptions: LanguageClientOptions = {
        documentSelector: [{ scheme: 'file', language: 'asmetal' }],
    };

    client = new LanguageClient('asmetal', 'AsmetaL Language Server', serverOptions, clientOptions);
    try {
        await client.start();
    } catch (error) {
        client = undefined;   // it never started: deactivate has nothing to stop
        window.showErrorMessage(
            `AsmetaL: could not start the language server (${error}). ` +
            'Install Java 21 or set "asmetal.java.home" to a JDK folder.');
    }
}

export function deactivate(): Thenable<void> | undefined {
    return client?.stop();
}

/** Java to run the server: the "asmetal.java.home" setting, then JAVA_HOME, then "java" on the PATH. */
function findJava(): string {
    const executable = process.platform === 'win32' ? 'java.exe' : 'java';
    const configured = workspace.getConfiguration('asmetal').get<string>('java.home');
    for (const home of [configured, process.env.JAVA_HOME]) {
        if (home) {
            const candidate = path.join(home, 'bin', executable);
            if (fs.existsSync(candidate)) return candidate;
        }
    }
    return 'java';
}
