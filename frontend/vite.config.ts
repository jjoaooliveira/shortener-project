import { fileURLToPath } from 'node:url'

import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vitest/config'

const page = (name: string) => fileURLToPath(new URL(name, import.meta.url))

export default defineConfig({
  base: '/app/',
  plugins: [react(), tailwindcss()],
  build: {
    rolldownOptions: {
      input: { main: page('index.html'), silentCallback: page('silent-callback.html') },
    },
  },
  server: {
    port: 5173,
    // Another port would not match the redirect URIs registered in the identity provider.
    strictPort: true,
    proxy: { '/api': 'http://localhost:8080' },
  },
  test: {
    environment: 'jsdom',
    environmentOptions: { jsdom: { url: 'http://localhost:5173/app/' } },
    // Vitest replaces the base with "/"; the empty values keep a local .env out of the tests.
    env: { BASE_URL: '/app/', VITE_OIDC_AUTHORITY: '', VITE_OIDC_CLIENT_ID: '' },
    include: ['src/**/*.test.{ts,tsx}'],
    setupFiles: ['src/test/setup.ts'],
    // Gives every spy its original behavior back, including the ones created once per file.
    mockReset: true,
    unstubGlobals: true,
  },
})
