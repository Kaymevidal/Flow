// The disposable stack: PostgreSQL container, real backend jar, built interface served by vite preview.
import { spawn, spawnSync, execFile } from 'node:child_process';
import { randomBytes, randomUUID } from 'node:crypto';
import { copyFileSync, existsSync, mkdtempSync, openSync, rmSync } from 'node:fs';
import { createServer } from 'node:net';
import { tmpdir } from 'node:os';
import { dirname, join, resolve } from 'node:path';
import { setTimeout as sleep } from 'node:timers/promises';
import { fileURLToPath } from 'node:url';
import { promisify } from 'node:util';

const exec = promisify(execFile);
const frontend = resolve(dirname(fileURLToPath(import.meta.url)), '..');
const jarSource = resolve(frontend, '../backend/target/flow-backend-0.1.0-SNAPSHOT.jar');
const vite = join(frontend, 'node_modules/vite/bin/vite.js');

export const work = mkdtempSync(join(tmpdir(), 'flow-e2e-'));
const container = `flow-e2e-${randomBytes(4).toString('hex')}`;
const dbPassword = randomBytes(16).toString('hex');
export const password = `frase longa de teste ${randomBytes(12).toString('hex')}`;

const children = new Set();
let backendProcess;
let backendEnv;
let keepWork = false;
let cleaned = false;
export let baseUrl;
export let backendUrl;

export function keepArtifacts() { keepWork = true; }

/** Synchronous, so that it also works from the exit and signal handlers. */
export function cleanup() {
  if (cleaned) return;
  cleaned = true;
  for (const child of children) child.kill('SIGKILL');
  spawnSync('docker', ['rm', '-f', container], { stdio: 'ignore' });
  if (!keepWork) rmSync(work, { recursive: true, force: true });
}
process.on('exit', cleanup);
for (const signal of ['SIGINT', 'SIGTERM', 'SIGHUP']) {
  process.on(signal, () => { cleanup(); process.exit(130); });
}

function start(command, args, options) {
  const child = spawn(command, args, options);
  children.add(child);
  child.once('exit', () => children.delete(child));
  return child;
}

function freePort() {
  return new Promise((done, fail) => {
    const server = createServer().once('error', fail);
    server.listen(0, '127.0.0.1', () => {
      const { port } = server.address();
      server.close(() => done(port));
    });
  });
}

async function until(what, check, child, seconds = 60) {
  const deadline = Date.now() + seconds * 1000;
  while (Date.now() < deadline) {
    if (child && child.exitCode !== null) break;
    try { if (await check()) return; } catch { /* not ready yet */ }
    await sleep(200);
  }
  keepWork = true;
  throw new Error(`${what} did not become ready; see the logs in ${work}`);
}

export async function sql(query) {
  const { stdout } = await exec('docker',
    ['exec', container, 'psql', '-U', 'flow', '-d', 'flow', '-v', 'ON_ERROR_STOP=1', '-qtAc', query]);
  return stdout.trim();
}

export const quote = (text) => `'${String(text).replaceAll("'", "''")}'`;

async function startDatabase() {
  await exec('docker', ['run', '--rm', '-d', '--name', container, '--tmpfs', '/var/lib/postgresql',
    '-e', 'POSTGRES_USER=flow', '-e', 'POSTGRES_DB=flow', '-e', 'POSTGRES_PASSWORD',
    '-p', '127.0.0.1::5432', 'postgres:18.7'], { env: { ...process.env, POSTGRES_PASSWORD: dbPassword } });
  const { stdout } = await exec('docker', ['port', container, '5432/tcp']);
  const port = stdout.trim().split(':').pop();
  // Over TCP: the server that runs during initialization listens on the socket only.
  await until('PostgreSQL', () => exec('docker', ['exec', container, 'pg_isready', '-h', '127.0.0.1', '-U', 'flow']));
  return port;
}

/** The command demands a terminal, which util-linux `script` provides. */
async function createAccount(jar, name, email) {
  const child = start('script', ['-qec', `java -jar '${jar}' create-account`, '/dev/null'],
    { cwd: work, env: backendEnv, stdio: ['pipe', 'pipe', 'pipe'] });
  const dialogue = [['Nome: ', name], ['E-mail: ', email], ['[s/N] ', 's'],
    ['Nova senha: ', password], ['Repita a senha: ', password]];
  let output = '';
  let seen = 0;
  child.stdout.on('data', async (chunk) => {
    output += chunk;
    if (!dialogue.length) return;
    const [prompt, answer] = dialogue[0];
    const at = output.indexOf(prompt, seen);
    if (at < 0) return;
    seen = at + prompt.length;
    dialogue.shift();
    await sleep(300); // lets readPassword turn the echo off
    child.stdin.write(`${answer}\n`);
  });
  const code = await new Promise((done) => {
    const timer = setTimeout(() => child.kill('SIGKILL'), 60_000);
    child.once('close', (status) => { clearTimeout(timer); done(status); });
  });
  if (code !== 0 || !output.includes('Conta criada.')) {
    throw new Error(`create-account failed (exit ${code}): ${output.replaceAll(password, '***')}`);
  }
  if (output.includes(password)) throw new Error('create-account echoed the password');
}

/** Further people exist only for isolation between tests: same credential hash as the real account. */
export async function addPerson(name, email) {
  const id = randomUUID();
  await sql(`insert into flow.users (id, email, created_at, display_name)
      values ('${id}', ${quote(email)}, now(), ${quote(name)});
    insert into flow.password_credentials (user_id, password_hash, updated_at)
      select '${id}', c.password_hash, now() from flow.password_credentials c
      join flow.users u on u.id = c.user_id where u.email = 'ana@example.test';`);
  return { id, name, email };
}

export async function startBackend() {
  const log = openSync(join(work, 'backend.log'), 'a');
  backendProcess = start('java', ['-jar', join(work, 'backend.jar')],
    { cwd: work, env: backendEnv, stdio: ['ignore', log, log] });
  await until('The backend', async () => (await fetch(`${backendUrl}/health/readiness`)).ok, backendProcess);
}

export async function stopBackend() {
  const child = backendProcess;
  if (!child || child.exitCode !== null) return;
  const exited = new Promise((done) => child.once('exit', done));
  child.kill('SIGTERM');
  const timer = setTimeout(() => child.kill('SIGKILL'), 10_000);
  await exited;
  clearTimeout(timer);
}

async function buildInterface(dist) {
  try {
    await exec(process.execPath, [vite, 'build', '--outDir', dist, '--emptyOutDir'],
      { cwd: frontend, maxBuffer: 1 << 24 });
  } catch (error) {
    throw new Error(`vite build failed:\n${error.stdout}\n${error.stderr}`);
  }
}

async function startPreview(dist) {
  const port = await freePort();
  const log = openSync(join(work, 'preview.log'), 'a');
  baseUrl = `http://localhost:${port}`;
  const child = start(process.execPath, [vite, 'preview', '--outDir', dist], {
    cwd: frontend, stdio: ['ignore', log, log],
    env: { ...process.env, FLOW_BACKEND_URL: backendUrl, FLOW_FRONTEND_PORT: String(port) },
  });
  await until('vite preview', async () => (await fetch(baseUrl)).ok, child, 30);
}

export async function setUp({ withInterface = true } = {}) {
  if (!existsSync(jarSource)) {
    throw new Error(`Backend jar not found: ${jarSource}\n`
      + 'Build it first: cd backend && ./mvnw -DskipTests package');
  }
  const jar = join(work, 'backend.jar');
  copyFileSync(jarSource, jar);
  const dist = join(work, 'dist');
  const built = withInterface ? buildInterface(dist) : Promise.resolve();
  built.catch(() => {});

  const databasePort = await startDatabase();
  const backendPort = await freePort();
  backendUrl = `http://127.0.0.1:${backendPort}`;
  const inherited = Object.fromEntries(Object.entries(process.env)
    .filter(([name]) => !name.startsWith('FLOW_') && !name.startsWith('SPRING_')));
  backendEnv = {
    ...inherited, LANG: 'C.UTF-8', LC_ALL: 'C.UTF-8',
    FLOW_DATABASE_URL: `jdbc:postgresql://127.0.0.1:${databasePort}/flow`,
    FLOW_DATABASE_USERNAME: 'flow', FLOW_DATABASE_PASSWORD: dbPassword,
    FLOW_SERVER_PORT: String(backendPort),
  };
  // Creates the schema too, so it has to precede the server.
  await createAccount(jar, 'Ana Conceição', 'ana@example.test');
  await startBackend();
  await built;
  if (withInterface) await startPreview(dist);
}
