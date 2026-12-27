// End-to-end suite: real Chrome, built interface, real backend, disposable PostgreSQL. Run: npm run test:e2e
import { after } from 'node:test';
import { cleanup, setUp, work } from './env.mjs';

const startedAt = Date.now();
try {
  await setUp();
} catch (error) {
  console.error(error.message);
  cleanup();
  process.exit(1);
}
console.log(`Environment ready in ${((Date.now() - startedAt) / 1000).toFixed(1)} s (${work})`);
await import('./scenarios.mjs');
// The server and the preview would otherwise keep the process alive.
after(cleanup);
