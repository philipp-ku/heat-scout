// Browser tests of the production build (#76): `npm run test:e2e`.
// They need Chromium once: `npx playwright install chromium`.
import { defineConfig } from '@playwright/test'

const HOST = '127.0.0.1'
const PORT = 4174
const ORIGIN = `http://${HOST}:${PORT}`

// Separate from dist/, because the small test extract replaces the real tile file there.
const OUT_DIR = 'dist-e2e'
const TILE_FIXTURE = 'e2e/fixtures/base-map-zoom-5-7.pmtiles'

export default defineConfig({
  testDir: 'e2e',
  outputDir: 'test-results',
  forbidOnly: Boolean(process.env.CI),
  reporter: 'list',
  timeout: 20_000,
  // Software rendering of the map takes a few seconds on a busy machine.
  expect: { timeout: 10_000 },
  use: { baseURL: ORIGIN, browserName: 'chromium', locale: 'en-US', trace: 'off' },
  projects: [
    { name: 'desktop', use: { viewport: { width: 1280, height: 800 } } },
    { name: 'phone', use: { viewport: { width: 375, height: 700 } } },
  ],
  webServer: {
    command: [
      `npx vite build --outDir ${OUT_DIR} --emptyOutDir`,
      `mkdir -p ${OUT_DIR}/basemap`,
      `cp ${TILE_FIXTURE} ${OUT_DIR}/basemap/tiles.pmtiles`,
      `npx vite preview --outDir ${OUT_DIR} --host ${HOST} --port ${PORT} --strictPort`,
    ].join(' && '),
    url: ORIGIN,
    // A server that already runs could serve an old build.
    reuseExistingServer: false,
    timeout: 60_000,
  },
})
