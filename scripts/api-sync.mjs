// Regenerates the API contract: exports the OpenAPI spec from the backend, then generates the TypeScript types.
// Works on Windows (mvnw.cmd), macOS and Linux (mvnw). Usage: pnpm api:sync
import { spawnSync } from 'node:child_process';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const root = resolve(dirname(fileURLToPath(import.meta.url)), '..');
const isWindows = process.platform === 'win32';

function run(command, args, cwd) {
  console.log(`> ${command} ${args.join(' ')}  (in ${cwd})`);
  // .cmd files (mvnw.cmd, pnpm.cmd) cannot be spawned directly on Windows; cmd.exe /c runs them (arguments are fixed strings, no user input).
  const [file, fileArgs] = isWindows ? ['cmd.exe', ['/c', command, ...args]] : [command, args];
  const result = spawnSync(file, fileArgs, { cwd, stdio: 'inherit', shell: false });
  if (result.error || result.status !== 0) {
    console.error(`api:sync failed at: ${command} ${args.join(' ')}`);
    process.exit(result.status ?? 1);
  }
}

const mvnw = isWindows ? '.\\mvnw.cmd' : './mvnw';
run(
  mvnw,
  [
    '-B',
    '-q',
    '-Dit.test=OpenApiSpecExportIT',
    '-Dtest=none',
    '-Dsurefire.failIfNoSpecifiedTests=false',
    '-Dsurefire.skip=true',
    'verify',
  ],
  resolve(root, 'backend'),
);
run('pnpm', ['--filter', '@hsp/shared', 'gen:api'], root);
console.log('api:sync done. Commit packages/shared/api if it changed.');
