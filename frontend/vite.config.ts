import react from '@vitejs/plugin-react'
import { defineConfig } from 'vitest/config'

// https://vite.dev/config/
export default defineConfig({
  plugins: [react()],
  server: {
    // The API of `docker compose up db api` (plan for #73, decision 6).
    proxy: { '/api': 'http://localhost:8080' },
  },
  test: {
    environment: 'jsdom',
    setupFiles: ['./src/test/setup.ts'],
    // Process imported CSS so computed styles (e.g. the full-screen map) are testable in jsdom.
    css: true,
  },
})
