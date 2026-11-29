/// <reference types="vitest/config" />
import react from '@vitejs/plugin-react';
import { defineConfig } from 'vite';

// The browser calls Answering only through /answering on its own origin (design D3).
// The dev server forwards it to ANSWERING_BASE_URL, as nginx does in Compose.
const answeringBaseUrl = process.env.ANSWERING_BASE_URL ?? 'http://localhost:8080';

export default defineConfig({
  plugins: [react()],
  server: {
    proxy: {
      // A regular expression, so only /answering/... is forwarded, as in nginx; /answeringX is not.
      '^/answering/': {
        target: answeringBaseUrl,
        // As nginx does: keep the browser's Host, send X-Forwarded-For and -Proto, and say which prefix
        // Answering was reached under.
        changeOrigin: false,
        xfwd: true,
        headers: { 'X-Forwarded-Prefix': '/answering' },
        rewrite: (path) => path.replace(/^\/answering/, ''),
      },
    },
  },
  test: {
    environment: 'jsdom',
  },
});
