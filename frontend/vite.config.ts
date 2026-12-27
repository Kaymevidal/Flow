import tailwindcss from '@tailwindcss/vite';
import react from '@vitejs/plugin-react';
import { defineConfig } from 'vitest/config';

// The project has no Node type definitions; only the environment is needed.
declare const process: { env: Record<string, string | undefined> };

const port = Number(process.env.FLOW_FRONTEND_PORT ?? 5173);
const target = process.env.FLOW_BACKEND_URL ?? 'http://127.0.0.1:8080';

// changeOrigin stays false so that the backend sees the browser's Host header.
const proxy = Object.fromEntries(
  ['session', 'tasks', 'health'].map((path) => [`^/${path}($|[/?])`, { target, changeOrigin: false }]),
);

const headers = { 'X-Content-Type-Options': 'nosniff', 'Referrer-Policy': 'same-origin' };

// cors: false because one origin needs none, and Vite would otherwise allow any localhost page.
const server = {
  host: 'localhost',
  port,
  strictPort: true,
  proxy,
  cors: false,
  // No Content-Security-Policy in development: it would break hot reload.
  headers: { ...headers, 'X-Frame-Options': 'DENY' },
};

export default defineConfig({
  plugins: [react(), tailwindcss()],
  server,
  preview: {
    ...server,
    headers: {
      'Content-Security-Policy':
        "default-src 'none'; script-src 'self'; style-src 'self'; img-src 'self'; connect-src 'self'; base-uri 'none'; form-action 'self'; frame-ancestors 'none'",
      ...headers,
    },
  },
  build: {
    sourcemap: false,
    assetsInlineLimit: 0,
    modulePreload: { polyfill: false },
  },
  test: {
    environment: 'jsdom',
    include: ['src/**/*.test.{ts,tsx}'],
    setupFiles: ['src/test/setup.ts'],
  },
});
