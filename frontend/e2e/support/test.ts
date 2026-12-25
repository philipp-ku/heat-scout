// The `test` of all browser tests. They run without a backend, so every request to the API is
// answered from fixtures; a test can replace a single answer with `page.route`.
import { test as base, type BrowserContext, type Route } from '@playwright/test'
import type { BuildingCheckLookupRequest, FoundAddress } from '../../src/api/types.ts'
import { candidatesResponse, foundNearby, matchResponse, torstrasse11 } from '../../src/test/addressFixtures.ts'
import { berlinBuildingCheckResponse, bothPotentialsResponse } from '../../src/test/buildingCheckFixtures.ts'
import { berlinInsideResponse } from '../../src/test/lookupFixtures.ts'
import { heatSupplyTile, heatSupplyTileJson } from './heatSupplyTiles.ts'

const TILE_PATH = /\/heat-supply-tiles\/[^/]+\/(\d+)\/(\d+)\/\d+\.mvt$/

export const test = base.extend<{ api: void }>({
  api: [
    async ({ context }, use) => {
      await answerApi(context)
      await use()
    },
    { auto: true },
  ],
})

async function answerApi(context: BrowserContext): Promise<void> {
  // A request without a fixture must not reach the proxy to a real API.
  await context.route('**/api/**', (route) => route.fulfill({ status: 404 }))
  await context.route('**/api/v1/addresses/search', (route) => {
    const { query } = route.request().postDataJSON() as { query: string }
    return route.fulfill({ json: query.startsWith('Jungfernstieg') ? matchResponse : candidatesResponse })
  })
  // Every place has an address right there, so its marker shows where the user clicked.
  await context.route('**/api/v1/addresses/nearest', (route) => {
    const { location } = route.request().postDataJSON() as Pick<FoundAddress, 'location'>
    return route.fulfill({ json: foundNearby({ ...torstrasse11, location }) })
  })
  await context.route('**/api/v1/heat-supply-areas/lookup', (route) => route.fulfill({ json: berlinInsideResponse }))
  await context.route('**/api/v1/building-check/lookup', (route) => {
    const { city } = route.request().postDataJSON() as BuildingCheckLookupRequest
    return route.fulfill({ json: city === 'HAMBURG' ? bothPotentialsResponse : berlinBuildingCheckResponse })
  })
  await context.route('**/api/v1/heat-supply-tiles/tilejson.json', (route) =>
    route.fulfill({ json: heatSupplyTileJson(new URL(route.request().url()).origin) }),
  )
  await context.route(TILE_PATH, answerTile)
}

function answerTile(route: Route): Promise<void> {
  const [, zoom, x] = TILE_PATH.exec(new URL(route.request().url()).pathname) ?? []
  return route.fulfill({
    contentType: 'application/vnd.mapbox-vector-tile',
    body: heatSupplyTile(Number(zoom), Number(x)),
  })
}
