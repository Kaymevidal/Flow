import assert from 'node:assert/strict';
import { request } from 'node:http';
import { setTimeout as sleep } from 'node:timers/promises';
import { after, before, describe, it } from 'node:test';
import { baseUrl, password, quote, sql, startBackend, stopBackend } from './env.mjs';
import {
  closeBrowser, count, createTask, eventually, gone, launch, ledger, listTasks, logIn, person,
  scenario, tabCount, ui, visible,
} from './harness.mjs';

const ana = { email: 'ana@example.test', name: 'Ana Conceição' };
const EXPIRED = 'Sua sessão expirou. Entre novamente.';
const UNREACHABLE = 'Não foi possível falar com o servidor. Verifique se ele está em execução.';

const seed = (who, total, prefix = 'Semente') => sql(`insert into flow.tasks
  (id, user_id, title, priority, created_at, updated_at, version)
  select gen_random_uuid(), u.id, ${quote(prefix)} || ' ' || lpad(g::text, 3, '0'), 'NORMAL',
    now() - (1000 - g) * interval '1 second', now(), 0
  from flow.users u, generate_series(1, ${total}) g where u.email = ${quote(who.email)}`);

const sessionCookie = async (context) =>
  (await context.cookies()).find((cookie) => cookie.name === 'SESSION');

async function endSessionOnServer(context) {
  const id = Buffer.from((await sessionCookie(context)).value, 'base64').toString();
  assert.equal(await sql(`delete from flow.spring_session where session_id = ${quote(id)} returning 1`), '1');
}

const bodyText = (page) => page.evaluate(() => document.body.innerText + document.body.innerHTML);

const fitsWidth = async (page, width, where) => assert.ok(
  await page.evaluate(() => document.documentElement.scrollWidth) <= width, `horizontal scroll: ${where} at ${width}px`);

async function tabTo(page, locator) {
  for (let step = 0; step < 40; step++) {
    if (await locator.evaluate((element) => element === document.activeElement)) return;
    await page.keyboard.press('Tab');
  }
  assert.fail(`not reachable with Tab: ${locator}`);
}
const focused = (locator, message) => eventually(async () =>
  assert.ok(await locator.evaluate((element) => element === document.activeElement)), message);

/** Runs in the page: visible text whose colour is too close to what is painted behind it. */
function lowContrast() {
  const canvas = document.createElement('canvas').getContext('2d', { willReadFrequently: true });
  const rgba = (colour) => {
    canvas.clearRect(0, 0, 1, 1);
    canvas.fillStyle = colour;
    canvas.fillRect(0, 0, 1, 1);
    return [...canvas.getImageData(0, 0, 1, 1).data];
  };
  const over = ([r, g, b, a], under) => [r, g, b].map((c, i) => (c * a + under[i] * (255 - a)) / 255);
  const luminance = (colour) => colour
    .map((c) => c / 255)
    .map((c) => (c <= 0.04045 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4))
    .reduce((sum, c, i) => sum + c * [0.2126, 0.7152, 0.0722][i], 0);
  const low = [];
  let measured = 0;
  const modal = document.querySelector('[role=dialog]');
  for (const element of (modal ?? document.body).querySelectorAll('*')) {
    const text = [...element.childNodes].filter((n) => n.nodeType === 3).map((n) => n.textContent).join('').trim();
    if (!text || element.closest('option, [aria-disabled=true]') || !element.checkVisibility()
      || element.getBoundingClientRect().width < 2) continue;
    const chain = [];
    for (let node = element; node; node = node.parentElement) chain.unshift(node);
    const background = chain.reduce((under, node) => over(rgba(getComputedStyle(node).backgroundColor), under),
      [255, 255, 255]);
    const style = getComputedStyle(element);
    const [light, dark] = [luminance(over(rgba(style.color), background)), luminance(background)]
      .sort((a, b) => b - a);
    const ratio = (light + 0.05) / (dark + 0.05);
    const size = parseFloat(style.fontSize);
    const needed = size >= 24 || (size >= 18.66 && Number(style.fontWeight) >= 700) ? 3 : 4.5;
    measured += 1;
    if (ratio < needed) low.push(`"${text.slice(0, 30)}" ${ratio.toFixed(2)} < ${needed}`);
  }
  return { measured, low };
}

before(launch);
after(closeBrowser);

describe('independent scenarios', { concurrency: true }, () => {
  scenario('main flow: protection, login, cookies, tasks, persistence, clean console', async (open) => {
    const { context, page, requests, console: messages } = await open();
    const at = ui(page);
    await visible(at.loginHeading);
    // Not 'networkidle': Chrome keeps the unread body of the 401 open.
    await sleep(500);
    assert.equal(requests.filter((r) => r.path.startsWith('/tasks')).length, 0, 'tasks requested without session');
    assert.equal(await at.newTask.count(), 0, 'task UI rendered without session');

    await at.email.fill(ana.email);
    await at.password.fill('uma senha errada qualquer');
    await at.enter.click();
    await visible(at.alert('E-mail ou senha incorretos.'));
    assert.equal(await at.password.inputValue(), '', 'password kept after failure');
    await logIn(page, ana);
    await visible(at.text(ana.name));
    await page.reload();
    await visible(at.newTask);
    assert.equal(await at.loginHeading.count(), 0);

    const session = await sessionCookie(context);
    assert.deepEqual(
      { httpOnly: session.httpOnly, secure: session.secure, sameSite: session.sameSite, domain: session.domain },
      { httpOnly: true, secure: true, sameSite: 'Strict', domain: 'localhost' });
    assert.doesNotMatch(await page.evaluate(() => document.cookie), /SESSION=/);
    assert.deepEqual(await page.evaluate(async () =>
      [localStorage.length, sessionStorage.length, (await indexedDB.databases()).length]), [0, 0, 0]);

    await visible(at.text('Nenhuma tarefa pendente.'));
    await tabCount(at.pendingTab, 0);
    await at.doneTab.click();
    await visible(at.text('Nenhuma tarefa concluída ainda.'));
    await at.pendingTab.click();

    const title = 'Revisão do orçamento 🚀 à tarde';
    const description = 'primeira linha\nsegunda linha: ção ✅';
    await createTask(page, { title, description, due: '2031-01-31', priority: 'Alta' });
    await visible(at.status('Tarefa criada.'));
    await createTask(page, { title: 'Prioridade normal' });
    await createTask(page, { title: 'Prioridade baixa', priority: 'Baixa' });
    await tabCount(at.pendingTab, 3);
    await count(at.pending, 3);
    const stored = await listTasks(page);
    assert.deepEqual(stored.map((t) => t.priority), ['LOW', 'NORMAL', 'HIGH'], 'newest first, one per priority');
    assert.deepEqual([stored[2].title, stored[2].description, stored[2].dueDate], [title, description, '2031-01-31']);
    for (const [name, label] of [[title, 'Alta'], ['Prioridade normal', 'Normal'], ['Prioridade baixa', 'Baixa']]) {
      await visible(at.pending.filter({ hasText: name }).getByText(label, { exact: false }).last());
    }

    const hostile = '<img src=x onerror="window.__xss=1">';
    await createTask(page, { title: hostile, description: '<script>window.__xss=2</script>' });
    await visible(at.pending.filter({ hasText: hostile }));
    await at.openTask(hostile).click();
    assert.equal(await at.description.inputValue(), '<script>window.__xss=2</script>');
    await page.keyboard.press('Escape');
    await gone(at.dialog);
    assert.equal(await page.evaluate(() => window.__xss), undefined, 'markup was executed');
    assert.equal(await page.locator('img[src="x"]').count(), 0);

    await at.newTask.click();
    await at.title.fill('Clique duplo');
    await at.create.dblclick();
    await gone(at.dialog);
    await tabCount(at.pendingTab, 5);
    assert.equal((await listTasks(page)).filter((t) => t.title === 'Clique duplo').length, 1, 'double submission');

    await at.openTask(title).click();
    await visible(page.getByRole('dialog', { name: 'Editar tarefa' }));
    assert.equal(await at.due.inputValue(), '2031-01-31');
    assert.equal(await at.description.inputValue(), description);
    await at.title.fill(`${title} (editada)`);
    await at.due.fill('');
    await at.save.click();
    await gone(at.dialog);
    await visible(at.status('Tarefa salva.'));
    const edited = (await listTasks(page)).find((t) => t.title === `${title} (editada)`);
    assert.deepEqual([edited.dueDate ?? null, edited.description, edited.priority], [null, description, 'HIGH']);

    await at.complete(edited.title).click();
    await visible(at.status('Tarefa concluída.'));
    await tabCount(at.pendingTab, 4);
    await tabCount(at.doneTab, 1);
    await count(at.pending, 4);
    assert.equal(await sql(`select completed_at is not null from flow.tasks where id = '${edited.id}'`), 't');
    await at.doneTab.click();
    await count(at.done, 1);
    await at.reopen(edited.title).click();
    await visible(at.status('Tarefa reaberta.'));
    await visible(at.text('Nenhuma tarefa concluída ainda.'));
    await tabCount(at.pendingTab, 5);
    assert.equal(await sql(`select completed_at is null from flow.tasks where id = '${edited.id}'`), 't');

    await page.reload();
    await count(at.pending, 5);
    await visible(at.openTask(edited.title));

    assert.ok(!(await bodyText(page)).includes(password), 'password left in the DOM');
    const unexpected = messages.filter((m) => ['error', 'warning'].includes(m.type)
      // Chrome itself logs the expected 401 of the session probe and of the wrong password.
      && !(m.text.startsWith('Failed to load resource') && m.text.includes('401') && m.url.endsWith('/session')));
    assert.deepEqual(unexpected, [], 'console errors or warnings');
  });

  scenario('too many attempts shows the wait, other accounts unaffected', async (open) => {
    const email = 'limite@example.test';
    const probe = await fetch(`${baseUrl}/session`);
    const token = probe.headers.getSetCookie().join(';').match(/XSRF-TOKEN=([^;]+)/)[1];
    const attempt = async () => (await fetch(`${baseUrl}/session`, {
      method: 'POST', body: JSON.stringify({ email, password: 'senha errada de propósito' }),
      headers: { 'Content-Type': 'application/json', Cookie: `XSRF-TOKEN=${token}`, 'X-XSRF-TOKEN': token },
    })).status;
    // Raises the delay to several seconds, so that the browser attempt surely falls inside it.
    for (const wait of [0, 0, 0, 0, 0, 1100, 2100]) {
      await sleep(wait);
      await eventually(async () => assert.equal(await attempt(), 401), 'failed attempt');
    }
    const { page } = await open();
    const at = ui(page);
    await at.email.fill(email);
    await at.password.fill('senha errada de propósito');
    await at.enter.click();
    await visible(at.alert(/Muitas tentativas\. Tente novamente em \d+ (segundos?|minutos?)\./));
    assert.equal(await at.password.inputValue(), '');
    await logIn(page, await person());
  });

  scenario('logout ends the session on the server; Back and reload show nothing', async (open) => {
    const who = await person('Nome Privado');
    await seed(who, 1, 'Segredo do logout');
    const { context, page } = await open();
    const at = ui(page);
    await logIn(page, who);
    await visible(at.openTask('Segredo do logout 001'));
    const old = (await sessionCookie(context)).value;
    const status = async (path) => (await fetch(baseUrl + path, { headers: { Cookie: `SESSION=${old}` } })).status;
    assert.equal(await status('/session'), 200);
    await at.leave.click();
    await visible(at.loginHeading);
    assert.deepEqual([await status('/session'), await status('/tasks')], [401, 401]);
    const nothingPrivate = async () => {
      await visible(at.loginHeading);
      assert.doesNotMatch(await bodyText(page), /Segredo do logout|Nome Privado/);
    };
    await nothingPrivate();
    await page.goto('about:blank');
    await page.goBack();
    await nothingPrivate();
    await page.reload();
    await nothingPrivate();
  });

  scenario('CSRF: header required, deleted cookie recovers, refusal retried once', async (open) => {
    const who = await person();
    const { context, page, requests } = await open();
    const at = ui(page);
    await logIn(page, who);
    const tasks = () => sql(`select count(*) from flow.tasks t join flow.users u on u.id = t.user_id
      where u.email = '${who.email}'`);
    await createTask(page, { title: 'Com token' });
    const raw = await page.evaluate(async () => (await fetch('/tasks', {
      method: 'POST', headers: { 'Content-Type': 'application/json', 'X-Test-Raw': '1' },
      body: JSON.stringify({ title: 'sem token' }),
    })).status);
    assert.equal(raw, 403);
    assert.equal(await tasks(), '1');

    await context.clearCookies({ name: 'XSRF-TOKEN' });
    await createTask(page, { title: 'Depois de apagar o cookie' });
    assert.equal(await tasks(), '2');

    // A second cookie of the same name, seen by the server on /tasks but not by the page: a real 403.
    await context.addCookies([{ name: 'XSRF-TOKEN', value: 'outro-valor', domain: 'localhost', path: '/tasks' }]);
    const posts = () => requests.filter((r) => r.method === 'POST' && r.path === '/tasks' && !r.headers['x-test-raw']);
    const before = posts().length;
    await at.newTask.click();
    await at.title.fill('Recusada');
    await at.create.click();
    await visible(at.alert('Algo deu errado. Tente novamente.'));
    await sleep(500);
    assert.equal(posts().length - before, 2, 'a 403 must be retried exactly once');
    assert.equal(await at.title.inputValue(), 'Recusada');
    await context.clearCookies({ name: 'XSRF-TOKEN', path: '/tasks' });
    await at.create.click();
    await gone(at.dialog);
    assert.equal(await tasks(), '3');
  });

  scenario('two tabs: 409 keeps the text; a removed task says so', async (open) => {
    const who = await person();
    await seed(who, 2, 'Disputada');
    const { context, page: first } = await open();
    await logIn(first, who);
    const second = await context.newPage();
    await second.goto('/');
    const [a, b] = [ui(first), ui(second)];
    await a.openTask('Disputada 001').click();
    await b.openTask('Disputada 001').click();
    await a.title.fill('Versão da primeira aba');
    await a.save.click();
    await gone(a.dialog);
    await b.title.fill('Texto da segunda aba');
    await b.save.click();
    await visible(b.alert('Esta tarefa foi alterada em outro lugar.'));
    assert.equal(await b.title.inputValue(), 'Texto da segunda aba');
    assert.equal((await listTasks(first)).filter((t) => t.title === 'Texto da segunda aba').length, 0);
    await second.getByRole('button', { name: 'Carregar versão atual' }).click();
    await eventually(async () => assert.equal(await b.title.inputValue(), 'Versão da primeira aba'), 'reload version');
    await b.title.fill('Agora sim');
    await b.save.click();
    await gone(b.dialog);
    await visible(b.openTask('Agora sim'));

    await a.openTask('Disputada 002').click();
    await sql(`delete from flow.tasks where title = 'Disputada 002'
      and user_id = (select id from flow.users where email = '${who.email}')`);
    await a.title.fill('Tarde demais');
    await a.save.click();
    await visible(a.text('Esta tarefa não existe mais.'));
  });

  scenario('session ended on the server: expired message and no task left', async (open) => {
    const who = await person('Nome Expirado');
    await seed(who, 2, 'Segredo expirado');
    const { context, page } = await open();
    const at = ui(page);
    const expired = async () => {
      await visible(at.loginHeading);
      await visible(at.text(EXPIRED));
      assert.equal(await at.dialog.count(), 0);
      assert.doesNotMatch(await bodyText(page), /Segredo expirado|Nome Expirado|Digitado depois/);
    };
    await logIn(page, who);
    await visible(at.openTask('Segredo expirado 001'));
    await endSessionOnServer(context);
    await at.complete('Segredo expirado 001').click();
    await expired();

    await logIn(page, who);
    await at.newTask.click();
    await at.title.fill('Digitado depois');
    await endSessionOnServer(context);
    await at.create.click();
    await expired();
  });

  scenario('isolation between two people, including after switching in one tab', async (open) => {
    const [first, other] = [await person('Primeira'), await person('Segunda')];
    await seed(first, 1, 'Só da primeira');
    await seed(other, 1, 'Só da segunda');
    const foreign = await sql(`select t.id from flow.tasks t join flow.users u on u.id = t.user_id
      where u.email = '${other.email}'`);
    const { page } = await open();
    const at = ui(page);
    await logIn(page, first);
    await count(at.pending, 1);
    await tabCount(at.pendingTab, 1);
    assert.doesNotMatch(await bodyText(page), /Só da segunda/);
    assert.equal(await page.evaluate(async (id) => (await fetch(`/tasks/${id}`)).status, foreign), 404);
    await at.leave.click();
    await logIn(page, other);
    await visible(at.openTask('Só da segunda 001'));
    await count(at.pending, 1);
    assert.doesNotMatch(await bodyText(page), /Só da primeira/);
  });

  scenario('load more beyond 50, without duplicates when the boundary moves', async (open) => {
    const who = await person();
    await seed(who, 55, 'Item');
    const { page } = await open();
    const at = ui(page);
    const more = page.getByRole('button', { name: 'Carregar mais' });
    await logIn(page, who);
    await count(at.pending, 50);
    await tabCount(at.pendingTab, 55);
    await seed(who, 1, 'Zz chegou depois');
    await sql(`update flow.tasks set created_at = now() + interval '1 minute' where title like 'Zz chegou%'
      and user_id = (select id from flow.users where email = '${who.email}')`);
    await more.click();
    await gone(more);
    const titles = (await at.pending.allInnerTexts()).map((text) => text.match(/(Item|Zz chegou depois) \d{3}/)[0]);
    assert.equal(new Set(titles).size, titles.length, 'duplicated items');
    assert.equal(titles.filter((t) => t.startsWith('Item')).length, 55);
    assert.deepEqual(titles.filter((t) => t.startsWith('Item')),
      Array.from({ length: 55 }, (_, i) => `Item ${String(55 - i).padStart(3, '0')}`), 'server order');
  });

  scenario('dates late in the evening in America/Sao_Paulo are not shifted', async (open) => {
    const zone = new Intl.DateTimeFormat('en-CA', { timeZone: 'America/Sao_Paulo' });
    const today = zone.format(new Date());
    const day = (offset) => new Date(Date.parse(`${today}T12:00:00Z`) + offset * 86_400_000).toISOString().slice(0, 10);
    const who = await person();
    const { page } = await open({ timezoneId: 'America/Sao_Paulo' },
      (p) => p.clock.setFixedTime(new Date(`${today}T23:30:00-03:00`)));
    const at = ui(page);
    await logIn(page, who);
    const cases = [['Para hoje', day(0), /hoje/i, false], ['Para amanhã', day(1), /amanhã/i, false],
      ['Era ontem', day(-1), /ontem/i, true], ['Bem depois', '2031-01-31', /31 de jan\.?( de)? 2031/, false]];
    for (const [title, due, shown, overdue] of cases) {
      await createTask(page, { title, due });
      const text = await at.pending.filter({ hasText: title }).innerText();
      assert.match(text, shown, title);
      assert.equal(/Venceu/.test(text), overdue, `overdue mark: ${title}`);
    }
    const stored = Object.fromEntries((await listTasks(page)).map((t) => [t.title, t.dueDate]));
    assert.deepEqual(stored, Object.fromEntries(cases.map(([title, due]) => [title, due])));
    await at.openTask('Para hoje').click();
    assert.equal(await at.due.inputValue(), day(0));
  });

  scenario('"Continuar editando" returns to the form and saves nothing', async (open) => {
    const who = await person();
    await seed(who, 1, 'Intacta');
    const { page, requests } = await open();
    const at = ui(page);
    await logIn(page, who);
    const changes = () => requests.filter((r) => r.path.startsWith('/tasks') && r.method !== 'GET')
      .map((r) => `${r.method} ${r.path.replace(/[0-9a-f-]{36}/, '{id}')}`);
    const keepEditing = page.getByRole('button', { name: 'Continuar editando' });
    const failures = [];
    for (const mode of ['new', 'edit']) {
      for (const how of ['mouse', 'keyboard']) {
        const seen = changes().length;
        if (mode === 'new') await at.newTask.click();
        else await at.openTask('Intacta 001').click();
        await at.title.fill(mode === 'new' ? 'Rascunho' : 'Intacta 001');
        if (mode === 'edit') await at.description.fill(`rascunho ${how}`);
        await page.keyboard.press('Escape');
        await visible(at.text('Descartar alterações?'));
        if (how === 'mouse') await keepEditing.click();
        else await keepEditing.press('Enter');
        await sleep(700);
        const sent = changes().slice(seen);
        if (sent.length || !await at.dialog.isVisible()) {
          failures.push(`${mode}/${how}: sent [${sent}], panel open: ${await at.dialog.isVisible()}`);
        }
        await page.reload();
        await visible(at.newTask);
      }
    }
    assert.deepEqual(failures, []);
  });

  scenario('completing and reopening inside the panel, with and without unsaved text', async (open) => {
    const who = await person();
    await seed(who, 2, 'Painel');
    const { page } = await open();
    const at = ui(page);
    const completeHere = page.getByRole('button', { name: 'Concluir tarefa' });
    const reopenHere = page.getByRole('button', { name: 'Reabrir tarefa' });
    const stored = async (id) => sql(`select title || '|' || (completed_at is not null)
      from flow.tasks where id = '${id}'`);
    await logIn(page, who);
    const [dirty, clean] = await listTasks(page);

    await at.openTask(clean.title).click();
    await completeHere.click();
    await gone(at.dialog);
    await visible(at.status('Tarefa concluída.'));
    assert.equal(await stored(clean.id), `${clean.title}|true`);
    await at.doneTab.click();
    await at.openTask(clean.title).click();
    await reopenHere.click();
    await gone(at.dialog);
    await visible(at.status('Tarefa reaberta.'));
    assert.equal(await stored(clean.id), `${clean.title}|false`);

    await at.pendingTab.click();
    await at.openTask(dirty.title).click();
    await at.title.fill('Texto ainda não salvo');
    await completeHere.click();
    await visible(reopenHere);
    assert.equal(await at.title.inputValue(), 'Texto ainda não salvo');
    assert.equal(await stored(dirty.id), `${dirty.title}|true`, 'completing must not save the text');
    await reopenHere.click();
    await visible(completeHere);
    assert.equal(await at.title.inputValue(), 'Texto ainda não salvo');
    assert.equal(await stored(dirty.id), `${dirty.title}|false`, 'reopening must not save the text');
    await completeHere.click();
    await visible(reopenHere);
    // The adopted version must be the current one, otherwise this is a false 409.
    await at.save.click();
    await gone(at.dialog);
    assert.equal(await stored(dirty.id), 'Texto ainda não salvo|true');
  });

  // Headless Chrome keeps every tab "visible", even behind another or minimized, so the event is dispatched.
  const lookAt = (page) => page.evaluate(() => document.dispatchEvent(new Event('visibilitychange')));

  for (const signsIn of [false, true]) {
    const what = signsIn ? 'signed in as someone else' : 'signed out';
    scenario(`a tab looked at again notices that another tab ${what}`, async (open) => {
      const [first, second] = [await person('Dona da Primeira Aba'), await person('Outra Pessoa')];
      await seed(first, 2, 'Segredo da aba');
      await seed(second, 1, 'Só da outra');
      const { context, page } = await open();
      const at = ui(page);
      await logIn(page, first);
      await visible(at.openTask('Segredo da aba 001'));
      const tab = await context.newPage();
      await tab.goto('/');
      await ui(tab).leave.click();
      await visible(ui(tab).loginHeading);
      if (signsIn) await logIn(tab, second);
      await lookAt(page);
      if (signsIn) {
        await visible(at.text(second.name));
        await visible(at.openTask('Só da outra 001'));
        await count(at.pending, 1);
        await tabCount(at.pendingTab, 1);
      } else {
        await visible(at.loginHeading);
        await visible(at.text(EXPIRED));
      }
      assert.doesNotMatch(await bodyText(page), /Segredo da aba|Dona da Primeira Aba/);
    });
  }

  scenario('no CORS permission for another origin, plain or preflight', async () => {
    const origin = 'http://localhost:9999';
    const answer = (method, path, headers) => new Promise((done, fail) => {
      request(baseUrl + path, { method, headers: { Origin: origin, ...headers } }, (response) => {
        response.resume();
        done(response);
      }).on('error', fail).end();
    });
    const allowed = [];
    for (const path of ['/session', '/tasks']) {
      for (const [method, headers] of [['GET', {}], ['OPTIONS', {
        'Access-Control-Request-Method': 'POST', 'Access-Control-Request-Headers': 'content-type,x-xsrf-token' }]]) {
        const response = await answer(method, path, headers);
        const names = Object.keys(response.headers).filter((name) => name.startsWith('access-control-allow-'));
        if (names.length) allowed.push(`${method} ${path} ${response.statusCode}: ${names.join(' ')}`);
      }
    }
    assert.deepEqual(allowed, []);
  });

  scenario('text contrast meets WCAG AA in light and dark', async (open) => {
    const who = await person();
    await seed(who, 2, 'Contraste');
    await sql(`update flow.tasks set priority = 'HIGH', due_date = '2020-01-01' where title = 'Contraste 001'
      and user_id = (select id from flow.users where email = '${who.email}')`);
    const failures = [];
    for (const colorScheme of ['light', 'dark']) {
      const { page } = await open({ colorScheme });
      const at = ui(page);
      const check = async (screen) => {
        const found = await page.evaluate(lowContrast);
        assert.ok(found.measured > 3, `nothing measured on ${screen}`);
        failures.push(...found.low.map((text) => `${colorScheme} ${screen}: ${text}`));
      };
      await at.email.fill(who.email);
      await at.password.fill('uma senha errada qualquer');
      await at.enter.click();
      await visible(at.alert('E-mail ou senha incorretos.'));
      await check('login');
      await logIn(page, who);
      await visible(at.openTask('Contraste 001'));
      await check('list');
      await at.openTask('Contraste 002').click();
      await check('panel');
      await at.cancel.click();
      await at.doneTab.click();
      await visible(at.text('Nenhuma tarefa concluída ainda.'));
      await check('empty');
    }
    assert.deepEqual(failures, []);
  });

  scenario('mobile 390x844 with touch, and 320 px without horizontal scroll', async (open) => {
    const who = await person('Nomecompridosemnenhumespaçoparaquebraralinhadocabeçalho');
    const long = 'x'.repeat(200);
    const { page } = await open({ viewport: { width: 390, height: 844 }, hasTouch: true, isMobile: true });
    const at = ui(page);
    const targets = async (where) => {
      const small = await page.evaluate(() => [...document.querySelectorAll('button, input, select, [role=tab]')]
        .filter((e) => e.checkVisibility() && !e.closest('[inert]'))
        .map((e) => ({ e: e.getAttribute('aria-label') || e.textContent || e.type, r: e.getBoundingClientRect() }))
        .filter(({ r }) => r.width && (r.height < 43.5 || r.width < 43.5))
        .map(({ e, r }) => `${e.slice(0, 30)} ${Math.round(r.width)}x${Math.round(r.height)}`));
      assert.deepEqual(small, [], `touch targets under 44px: ${where}`);
    };
    await visible(at.loginHeading);
    await targets('login');
    await fitsWidth(page, 390, 'login');
    await logIn(page, who);
    await at.newTask.tap();
    const box = await at.dialog.boundingBox();
    assert.ok(box.width >= 389, `panel is not full screen: ${box.width}px`);
    await targets('panel');
    await at.title.fill(long);
    await at.create.tap();
    await gone(at.dialog);
    await at.newTask.tap();
    await at.title.fill('Toque');
    await at.create.tap();
    await gone(at.dialog);
    await targets('list');
    await at.complete('Toque').tap();
    await at.doneTab.tap();
    await count(at.done, 1);
    await at.pendingTab.tap();
    for (const width of [390, 320]) {
      await page.setViewportSize({ width, height: 700 });
      await fitsWidth(page, width, 'list');
      await at.openTask(long).tap();
      await visible(at.dialog);
      await fitsWidth(page, width, 'panel');
      await at.cancel.tap();
      await gone(at.dialog);
    }
    await at.leave.tap();
    await fitsWidth(page, 320, 'login');
  });

  scenario('keyboard only: login, create, focus trap and return, discard, complete', async (open) => {
    const who = await person();
    const { page } = await open();
    const at = ui(page);
    const key = (name) => page.keyboard.press(name);
    await visible(at.loginHeading);
    await tabTo(page, at.email);
    await page.keyboard.type(who.email);
    await tabTo(page, at.password);
    await page.keyboard.type(password);
    await key('Enter');
    await visible(at.newTask);

    await tabTo(page, at.newTask);
    await key('Enter');
    await visible(at.dialog);
    const inside = () => eventually(async () => assert.ok(await at.dialog.evaluate(
      (dialog) => dialog.contains(document.activeElement))), 'focus inside the panel', 1000);
    await inside();
    for (const name of ['Tab', 'Shift+Tab']) {
      for (let step = 0; step < 14; step++) {
        await key(name);
        await inside();
      }
    }
    await key('Escape');
    await gone(at.dialog);
    await focused(at.newTask, 'focus returns to "Nova tarefa"');

    await key('Enter');
    await tabTo(page, at.title);
    await page.keyboard.type('Feita no teclado');
    await tabTo(page, at.create);
    await key('Enter');
    await gone(at.dialog);
    await focused(at.newTask, 'focus returns after creating');

    await tabTo(page, at.openTask('Feita no teclado'));
    await key('Enter');
    await visible(at.dialog);
    await key('Escape');
    await gone(at.dialog);
    await focused(at.openTask('Feita no teclado'), 'focus returns to the task');
    await key('Enter');
    await tabTo(page, at.title);
    await page.keyboard.type(' alterada');
    await key('Escape');
    await tabTo(page, page.getByRole('button', { name: 'Descartar', exact: true }));
    await key('Enter');
    await gone(at.dialog);
    assert.equal((await listTasks(page))[0].title, 'Feita no teclado');

    await tabTo(page, at.complete('Feita no teclado'));
    await key('Space');
    await visible(at.status('Tarefa concluída.'));
    await tabTo(page, at.pendingTab);
    await key('ArrowRight');
    if (!await at.doneTab.evaluate((e) => e === document.activeElement)) await tabTo(page, at.doneTab);
    await key('Enter');
    await count(at.done, 1);
    await tabTo(page, at.leave).catch(async () => { await key('Shift+Tab'); await tabTo(page, at.leave); });
    await key('Enter');
    await visible(at.loginHeading);
  });
});

describe('list failure', () => {
  // Renaming the table breaks every list, so this cannot share the database with other scenarios.
  scenario('"Tentar novamente" loads the list after the server failed to', async (open) => {
    const who = await person();
    await seed(who, 1, 'Volta');
    const { page } = await open();
    const at = ui(page);
    await logIn(page, who);
    await visible(at.openTask('Volta 001'));
    const retry = page.getByRole('button', { name: 'Tentar novamente' });
    await sql('alter table flow.tasks rename to tasks_away');
    try {
      await page.reload();
      await visible(at.alert('Algo deu errado. Tente novamente.'));
      await visible(retry);
      assert.doesNotMatch(await bodyText(page), /Nenhuma tarefa|tasks_away|Internal Server Error/);
    } finally {
      await sql('alter table flow.tasks_away rename to tasks');
    }
    await retry.click();
    await visible(at.openTask('Volta 001'));
    await gone(retry);
  });
});

describe('backend unavailable', () => {
  after(async () => { await stopBackend(); });

  scenario('clear message while stopped, and recovery after restart', async (open) => {
    const who = await person();
    const { page } = await open();
    const { page: loggedOut } = await open();
    const at = ui(page);
    const out = ui(loggedOut);
    await logIn(page, who);
    await visible(out.loginHeading);
    await at.newTask.click();
    await at.title.fill('Escrita sem servidor');

    await stopBackend();
    await at.create.click();
    await visible(at.alert(UNREACHABLE));
    assert.equal(await at.title.inputValue(), 'Escrita sem servidor');
    await out.email.fill(who.email);
    await out.password.fill(password);
    await out.enter.click();
    await visible(out.alert(UNREACHABLE));
    const third = await page.context().newPage();
    await third.goto('/');
    await visible(ui(third).text(UNREACHABLE));

    await startBackend();
    await at.create.click();
    await gone(at.dialog);
    assert.equal((await listTasks(page)).length, 1);
    const retry = third.getByRole('button', { name: 'Tentar novamente' });
    if (await retry.count()) await retry.click(); else await third.reload();
    await visible(ui(third).openTask('Escrita sem servidor'));
    await logIn(loggedOut, who);
  });
});

describe('everything the browser did', () => {
  it('stayed on one origin, with no page error, CSP violation or leaked password', () => {
    const foreign = ledger.requests.filter((r) => !r.url.startsWith(`${baseUrl}/`));
    assert.deepEqual(foreign.map((r) => r.url), [], 'requests to other origins');
    assert.deepEqual(ledger.pageErrors, []);
    assert.deepEqual(ledger.console.filter((m) => /CSP violation|Content Security Policy/.test(m.text)), []);
    const forms = [password, encodeURIComponent(password), password.replaceAll(' ', '+')];
    const leaked = (text) => forms.some((form) => text.includes(form));
    assert.equal(ledger.requests.filter((r) => leaked(r.url)).length, 0, 'password in a URL');
    assert.equal(ledger.console.filter((m) => leaked(m.text)).length, 0, 'password in the console');
    const carriers = ledger.requests.filter((r) => leaked(r.body ?? ''));
    assert.ok(carriers.every((r) => r.method === 'POST' && r.path === '/session'), 'password sent elsewhere');
  });

  it('sent X-XSRF-TOKEN with every change', () => {
    const changes = ledger.requests.filter((r) => !['GET', 'HEAD'].includes(r.method) && !r.headers['x-test-raw']);
    assert.ok(changes.length > 30, `only ${changes.length} changes seen`);
    const without = changes.filter((r) => !r.headers['x-xsrf-token']);
    assert.deepEqual(without.map((r) => `${r.method} ${r.path}`), []);
  });
});
