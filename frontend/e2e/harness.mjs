// Browser plumbing shared by the scenarios: contexts that record what they did, and failure screenshots.
import assert from 'node:assert/strict';
import { join } from 'node:path';
import { setTimeout as sleep } from 'node:timers/promises';
import { it } from 'node:test';
import { chromium } from 'playwright-core';
import { addPerson, baseUrl, keepArtifacts, password, work } from './env.mjs';

export const ledger = { requests: [], console: [], pageErrors: [] };
let browser;
let people = 0;
let loginQueue = Promise.resolve();

export async function launch() {
  browser = await chromium.launch({
    executablePath: '/usr/bin/google-chrome',
    handleSIGINT: false, handleSIGTERM: false, handleSIGHUP: false,
  });
}
export const closeBrowser = () => browser?.close();

export function person(name = 'Pessoa de Teste') {
  people += 1;
  return addPerson(name, `p${people}@example.test`);
}

function record(context, own) {
  context.on('request', (request) => {
    const url = new URL(request.url());
    const entry = { url: request.url(), path: url.pathname, method: request.method(),
      headers: request.headers(), body: request.postData() };
    ledger.requests.push(entry);
    own.requests.push(entry);
  });
  context.on('console', (message) => {
    const entry = { type: message.type(), text: message.text(), url: message.location().url };
    ledger.console.push(entry);
    own.console.push(entry);
  });
  context.on('weberror', (error) => ledger.pageErrors.push(String(error.error())));
}

/** A scenario gets `open()`, which returns an isolated browser context with one page. */
export function scenario(name, body) {
  it(name, { timeout: 60_000 }, async () => {
    const contexts = [];
    const open = async (options = {}, prepare) => {
      const context = await browser.newContext({ baseURL: baseUrl, locale: 'pt-BR', ...options });
      context.setDefaultTimeout(5000);
      contexts.push(context);
      const own = { requests: [], console: [] };
      record(context, own);
      await context.addInitScript(() => addEventListener('securitypolicyviolation',
        (event) => console.error(`CSP violation: ${event.violatedDirective} ${event.blockedURI}`)));
      const page = await context.newPage();
      await prepare?.(page);
      await page.goto('/');
      return { context, page, ...own };
    };
    try {
      await body(open);
    } catch (error) {
      keepArtifacts();
      let index = 0;
      for (const context of contexts) {
        for (const page of context.pages()) {
          const file = join(work, `${name.replace(/\W+/g, '-')}-${index++}.png`);
          await page.screenshot({ path: file }).then(
            () => console.log(`screenshot: ${file}`), () => {});
        }
      }
      throw error;
    } finally {
      await Promise.all(contexts.map((context) => context.close()));
    }
  });
}

export const escape = (text) => text.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');

export const ui = (page) => ({
  loginHeading: page.getByRole('heading', { name: 'Entrar no Flow' }),
  email: page.getByLabel('E-mail', { exact: true }),
  password: page.getByLabel('Senha', { exact: true }),
  enter: page.getByRole('button', { name: 'Entrar', exact: true }),
  leave: page.getByRole('button', { name: 'Sair', exact: true }),
  newTask: page.getByRole('button', { name: 'Nova tarefa', exact: true }),
  dialog: page.getByRole('dialog'),
  title: page.getByLabel('Título', { exact: true }),
  description: page.getByRole('textbox', { name: 'Descrição', exact: true }),
  due: page.getByLabel('Prazo', { exact: true }),
  priority: page.getByRole('combobox', { name: 'Prioridade', exact: true }),
  create: page.getByRole('button', { name: 'Criar tarefa', exact: true }),
  save: page.getByRole('button', { name: 'Salvar', exact: true }),
  cancel: page.getByRole('button', { name: 'Cancelar', exact: true }),
  pendingTab: page.getByRole('tab', { name: /^Pendentes/ }),
  doneTab: page.getByRole('tab', { name: /^Concluídas/ }),
  pending: page.getByRole('list', { name: 'Tarefas pendentes' }).getByRole('listitem'),
  done: page.getByRole('list', { name: 'Tarefas concluídas' }).getByRole('listitem'),
  complete: (title) => page.getByRole('button', { name: `Concluir: ${title}`, exact: true }),
  reopen: (title) => page.getByRole('button', { name: `Reabrir: ${title}`, exact: true }),
  openTask: (title) => page.getByRole('button', { name: new RegExp(`^${escape(title)}`) }),
  alert: (text) => page.getByRole('alert').filter({ hasText: text }),
  status: (text) => page.getByRole('status').filter({ hasText: text }),
  text: (text) => page.getByText(text),
});

export const visible = (locator) => locator.waitFor({ state: 'visible' });
export const gone = (locator) => locator.waitFor({ state: 'hidden' });

export async function eventually(check, message, timeout = 5000) {
  const deadline = Date.now() + timeout;
  for (;;) {
    try { return await check(); } catch (error) {
      if (Date.now() > deadline) throw new Error(`${message}: ${error.message}`);
      await sleep(100);
    }
  }
}

export const count = (locator, expected, message = 'element count') =>
  eventually(async () => assert.equal(await locator.count(), expected), message);
export const tabCount = (locator, expected) => eventually(async () => {
  const name = await locator.evaluate((tab) => tab.getAttribute('aria-label') ?? tab.textContent);
  assert.match(name, new RegExp(`\\D${expected}\\D*$`));
}, `tab count ${expected}`);

/** One at a time: the backend limits how many password hashes it computes at once. */
export async function logIn(page, who, secret = password) {
  const turn = loginQueue.then(async () => {
    const at = ui(page);
    await at.email.fill(who.email);
    await at.password.fill(secret);
    await at.enter.click();
    await visible(at.newTask);
  });
  loginQueue = turn.catch(() => {});
  await turn;
}

export async function createTask(page, { title, description, due, priority }) {
  const at = ui(page);
  await at.newTask.click();
  await at.title.fill(title);
  if (description) await at.description.fill(description);
  if (due) await at.due.fill(due);
  if (priority) await at.priority.selectOption({ label: priority });
  await at.create.click();
  await gone(at.dialog);
  await visible(at.openTask(title));
}

export const listTasks = (page) => page.evaluate(async () =>
  (await (await fetch('/tasks?size=100')).json()).items);
