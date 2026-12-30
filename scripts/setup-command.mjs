// Operator commands for LOCAL work (F-002, design 5.6). On a server the operator runs the jar directly:
//   HSP_SETUP_SOCIETY_NAME=... HSP_SETUP_ADMIN_NAME=... HSP_SETUP_ADMIN_MOBILE=... HSP_SETUP_ADMIN_EMAIL=... java -jar hsp-backend.jar setup
// This script asks for the values and passes them as environment variables, so nobody fights with quotes on Windows.
//   pnpm setup:first-society     the first society and its first Society Admin
//   pnpm setup:change-mobile     a new mobile number for a person (E-6)
//   pnpm setup:change-email      another login e-mail address for a person who cannot read the old one (F-025 AC-10.2)
//   pnpm setup:renew-invite      30 more days for a Society Admin who has not logged in yet (F-025 AC-10.3)
//   pnpm setup:free-number       opens a number for one network address when somebody else keeps asking for its codes (B-089)
//   pnpm setup:mail-check        one test mail without a code (F-025 AC-10.5)
// Values can also be given in advance as HSP_SETUP_* environment variables; then nothing is asked.
import { spawn } from 'node:child_process';
import { createInterface } from 'node:readline/promises';
import { fileURLToPath } from 'node:url';
import path from 'node:path';

const COMMANDS = {
  'first-society': {
    command: 'setup',
    fields: [
      ['HSP_SETUP_SOCIETY_NAME', 'Society name'],
      ['HSP_SETUP_ADMIN_NAME', 'Name of the first Society Admin'],
      ['HSP_SETUP_ADMIN_MOBILE', 'Mobile number of the first Society Admin'],
      ['HSP_SETUP_ADMIN_EMAIL', 'E-mail address of the first Society Admin (the login codes go there)'],
    ],
  },
  'change-mobile': {
    command: 'change-mobile',
    fields: [
      ['HSP_SETUP_OLD_MOBILE', 'Old mobile number'],
      ['HSP_SETUP_NEW_MOBILE', 'New mobile number'],
    ],
  },
  'change-email': {
    command: 'change-email',
    fields: [
      ['HSP_SETUP_MOBILE', 'Mobile number of the person'],
      ['HSP_SETUP_NEW_EMAIL', 'New e-mail address (the login codes go there)'],
    ],
  },
  'renew-invite': {
    command: 'renew-invite',
    fields: [['HSP_SETUP_MOBILE', 'Mobile number of the invited Society Admin']],
  },
  'free-number': {
    command: 'free-number',
    fields: [
      ['HSP_SETUP_MOBILE', 'Mobile number of the person (call it back first, see README)'],
      ['HSP_SETUP_NETWORK_ADDRESS', 'Public network address that the person read out'],
    ],
  },
  'mail-check': {
    command: 'mail-check',
    fields: [['HSP_SETUP_MAIL_TO', 'E-mail address for the test mail']],
  },
};

const name = process.argv[2];
const spec = COMMANDS[name];
if (!spec) {
  console.error(`Usage: node scripts/setup-command.mjs <${Object.keys(COMMANDS).join('|')}>`);
  process.exit(2);
}

const env = { ...process.env };
const missing = spec.fields.filter(([key]) => !env[key]);
if (missing.length > 0) {
  const rl = createInterface({ input: process.stdin, output: process.stdout });
  for (const [key, label] of missing) {
    env[key] = (await rl.question(`${label}: `)).trim();
  }
  rl.close();
}

const backend = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..', 'backend');
const isWindows = process.platform === 'win32';
const wrapper = isWindows ? '.\\mvnw.cmd' : './mvnw';
const mavenArgs = ['-q', 'spring-boot:run', `-Dspring-boot.run.arguments=${spec.command}`];
// .cmd files cannot be spawned directly on Windows; cmd.exe /c runs them (no user input in the arguments: the values go by environment)
const [file, fileArgs] = isWindows ? ['cmd.exe', ['/c', wrapper, ...mavenArgs]] : [wrapper, mavenArgs];
// spring-boot:run starts the `local` profile (backend/pom.xml); the first argument is the command
const child = spawn(file, fileArgs, { cwd: backend, env, stdio: 'inherit', shell: false });
child.on('exit', (code) => process.exit(code ?? 1));
