import { addProtocol, setWorkerUrl } from 'maplibre-gl'
import workerUrl from 'maplibre-gl/dist/maplibre-gl-worker.mjs?worker&url'
import { Protocol } from 'pmtiles'

let isSetUp = false

/**
 * Prepares MapLibre for the self-hosted base map (ADR-0006): sets the URL of the bundled worker,
 * which MapLibre cannot find on its own in a Vite build, and registers the pmtiles:// protocol.
 * Both are global in MapLibre, so only the first call has an effect.
 */
export function setUpMapLibre(): void {
  if (isSetUp) {
    return
  }
  setWorkerUrl(workerUrl)
  addProtocol('pmtiles', new Protocol().tile)
  isSetUp = true
}
