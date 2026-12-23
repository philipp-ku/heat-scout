// #76: without a usable tile file the map stays empty, but the address search still works.
import { expect } from '@playwright/test'
import { torstrasse11 } from '../src/test/addressFixtures.ts'
import { test } from './support/test.ts'

const TILE_FILE_ANSWERS = [
  { name: 'missing', answer: { status: 404, body: '' } },
  // What a server with a fallback to index.html answers for a missing file.
  { name: 'broken', answer: { status: 200, contentType: 'text/html', body: '<!doctype html>' } },
]

for (const { name, answer } of TILE_FILE_ANSWERS) {
  test(`given a ${name} tile file, when the user searches an address, then a suggestion can be selected`, async ({
    page,
  }) => {
    await page.route('**/basemap/tiles.pmtiles', (route) => route.fulfill(answer))
    const tileAnswer = page.waitForResponse('**/basemap/tiles.pmtiles')
    await page.goto('/')
    await tileAnswer
    const search = page.getByRole('combobox', { name: 'Address' })

    await search.fill('Torstr 1')
    await page.getByRole('option', { name: torstrasse11.formatted }).click()

    await expect(search).toHaveValue(torstrasse11.formatted)
  })
}
