// US-205, #76 criteria 2 and 4: the base map is complete and comes from our own host only.
import { expect, type Response } from '@playwright/test'
import { isTopEdgeBlank, waitForDrawnMap } from './support/map.ts'
import { test } from './support/test.ts'

// vite preview answers unknown paths with index.html and status 200, so the status alone does
// not show that a file exists; the content type does.
const HTML = 'text/html'

function pathOf(response: Response): string {
  return decodeURIComponent(new URL(response.url()).pathname)
}

function contentType(response: Response): string {
  return response.headers()['content-type'] ?? ''
}

test('given the start page, when the map has drawn, then every resource was loaded from the own origin', async ({
  page,
  context,
  baseURL,
}) => {
  const requestedUrls: URL[] = []
  const responses: Response[] = []
  const errors: string[] = []
  // The context also reports the requests of the map's web workers.
  context.on('request', (request) => requestedUrls.push(new URL(request.url())))
  context.on('response', (response) => responses.push(response))
  page.on('console', (message) => {
    if (message.type() === 'error') {
      errors.push(message.text())
    }
  })
  page.on('pageerror', (error) => errors.push(error.message))
  const responsesTo = (path: RegExp) => responses.filter((response) => path.test(pathOf(response)))

  await page.goto('/')
  await waitForDrawnMap(page)
  await page.waitForLoadState('networkidle')

  await test.step('no request to another origin', () => {
    // data: and blob: URLs are created by the page itself and are not requests to a host.
    const remote = requestedUrls.filter((url) => !['data:', 'blob:'].includes(url.protocol))
    expect(remote).not.toHaveLength(0)
    expect(remote.filter((url) => url.origin !== baseURL).map(String)).toEqual([])
  })

  await test.step('the map worker runs from a script of the own origin', () => {
    const workerUrls = page.workers().map((worker) => worker.url())
    expect(workerUrls).not.toHaveLength(0)
    for (const url of workerUrls) {
      expect(url.startsWith(`${baseURL}/`), url).toBe(true)
      const script = responses.find((response) => response.url() === url)
      expect(script && contentType(script), url).toContain('javascript')
    }
  })

  await test.step('tiles are answered as byte ranges', () => {
    const tiles = responsesTo(/^\/basemap\/tiles\.pmtiles$/)
    expect(tiles).not.toHaveLength(0)
    expect(tiles.map((response) => response.status())).toEqual(tiles.map(() => 206))
  })

  await test.step('glyphs are font files', () => {
    const glyphs = responsesTo(/^\/basemap\/fonts\//)
    expect(glyphs).not.toHaveLength(0)
    for (const response of glyphs) {
      expect(pathOf(response)).toMatch(/^\/basemap\/fonts\/Noto Sans (Regular|Medium|Italic)\/\d+-\d+\.pbf$/)
      expect(response.status(), pathOf(response)).toBe(200)
      expect(contentType(response), pathOf(response)).not.toContain(HTML)
    }
  })

  await test.step('the sprite is an index and an image', () => {
    const [index] = responsesTo(/^\/basemap\/sprites\/light(@2x)?\.json$/)
    const [image] = responsesTo(/^\/basemap\/sprites\/light(@2x)?\.png$/)
    expect(index && contentType(index)).toContain('application/json')
    expect(image && contentType(image)).toContain('image/png')
  })

  expect(errors).toEqual([])
})

test('given the start page, when the map has drawn, then it reaches the top of the page', async ({ page }) => {
  await page.goto('/')
  await waitForDrawnMap(page)

  expect(await isTopEdgeBlank(page)).toBe(false)
})
