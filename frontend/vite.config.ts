import react from '@vitejs/plugin-react'
import { configDefaults, defineConfig } from 'vitest/config'

// https://vite.dev/config/
export default defineConfig({
  plugins: [react()],
  build: {
    // The app and the page with the data sources (#162).
    rolldownOptions: { input: ['index.html', 'sources.html'] },
  },
  server: {
    // The API of `docker compose up db api` (plan for #73, decision 6).
    proxy: { '/api': 'http://localhost:8080' },
    // The tests of the map credits read the documented attribution texts from outside frontend/.
    fs: { allow: ['.', '../docs'] },
  },
  test: {
    environment: 'jsdom',
    setupFiles: ['./src/test/setup.ts'],
    // Process imported CSS so computed styles (e.g. the full-screen map) are testable in jsdom.
    css: true,
    // Browser tests run with Playwright (`npm run test:e2e`).
    exclude: [...configDefaults.exclude, 'e2e/**'],
  },
})
