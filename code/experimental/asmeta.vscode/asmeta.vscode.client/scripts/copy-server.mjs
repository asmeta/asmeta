// Copies the language server jar built by Maven into the extension (server/asmeta-server.jar).
// If the jar does not exist yet (a fresh clone), the server is built first.
import { copyFileSync, existsSync, mkdirSync } from 'node:fs';
import { spawnSync } from 'node:child_process';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const root = resolve(dirname(fileURLToPath(import.meta.url)), '..');
const source = resolve(root, '../asmeta.vscode.server/target/asmeta-server.jar');
const target = resolve(root, 'server/asmeta-server.jar');

if (!existsSync(source)) {
  // Fresh clone: build the server once. After changing the server, run "npm run build-server".
  console.log('Server jar not found: building it with Maven...');
  const build = spawnSync('npm', ['run', 'build-server'], { cwd: root, stdio: 'inherit', shell: true });
  if (build.status !== 0 || !existsSync(source)) {
    console.error('Could not build the server. Check that Maven and a JDK are installed.');
    process.exit(1);
  }
}
mkdirSync(dirname(target), { recursive: true });
copyFileSync(source, target);
console.log(`Copied ${source} -> ${target}`);
