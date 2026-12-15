// Copies the language server jar built by Maven into the extension (server/asmeta-server.jar).
// Build it first with "mvn package" in ../asmeta.vscode.server.
import { copyFileSync, existsSync, mkdirSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const root = resolve(dirname(fileURLToPath(import.meta.url)), '..');
const source = resolve(root, '../asmeta.vscode.server/target/asmeta-server.jar');
const target = resolve(root, 'server/asmeta-server.jar');

if (!existsSync(source)) {
  console.error(`Server jar not found: ${source}\nRun "mvn package" in asmeta.vscode.server first.`);
  process.exit(1);
}
mkdirSync(dirname(target), { recursive: true });
copyFileSync(source, target);
console.log(`Copied ${source} -> ${target}`);
