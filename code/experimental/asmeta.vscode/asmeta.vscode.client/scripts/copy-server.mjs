// Copies the language server jar built by Maven into the extension (server/asmeta-server.jar).
// The server is built first if the jar is missing (a fresh clone) or older than its sources.
// A parser reinstalled in the local Maven repository is not detected: run "npm run build-server".
import { copyFileSync, existsSync, mkdirSync, readdirSync, statSync } from 'node:fs';
import { spawnSync } from 'node:child_process';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const root = resolve(dirname(fileURLToPath(import.meta.url)), '..');
const server = resolve(root, '../asmeta.vscode.server');
const source = resolve(server, 'target/asmeta-server.jar');
const target = resolve(root, 'server/asmeta-server.jar');

// Newest modification time of the files under dir, in milliseconds.
function newest(dir) {
  let time = 0;
  for (const entry of readdirSync(dir, { withFileTypes: true })) {
    const path = resolve(dir, entry.name);
    time = Math.max(time, entry.isDirectory() ? newest(path) : statSync(path).mtimeMs);
  }
  return time;
}

const changed = !existsSync(source)
  || Math.max(newest(resolve(server, 'src/main')), statSync(resolve(server, 'pom.xml')).mtimeMs) > statSync(source).mtimeMs;

if (changed) {
  console.log(existsSync(source) ? 'Server sources changed: rebuilding it with Maven...' : 'Server jar not found: building it with Maven...');
  const build = spawnSync('npm', ['run', 'build-server'], { cwd: root, stdio: 'inherit', shell: true });
  if (build.status !== 0 || !existsSync(source)) {
    console.error('Could not build the server. Check that Maven and a JDK are installed.');
    process.exit(1);
  }
}
mkdirSync(dirname(target), { recursive: true });
copyFileSync(source, target);
console.log(`Copied ${source} -> ${target}`);
