import workerUrl from 'maplibre-gl/dist/maplibre-gl-worker.mjs?worker&url'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('maplibre-gl', () => import('../test/fakeMaplibre.ts'))

// The setup runs once per page, so every test loads a fresh copy of the module.
describe('setUpMapLibre', () => {
  beforeEach(() => {
    vi.resetModules()
    vi.clearAllMocks()
  })

  afterEach(() => {
    vi.unstubAllGlobals()
  })

  async function load() {
    const { setUpMapLibre } = await import('./mapLibreSetup.ts')
    const { setWorkerUrl, addProtocol } = vi.mocked(await import('maplibre-gl'))
    return { setUpMapLibre, setWorkerUrl, addProtocol }
  }

  it('given a fresh page, when set up, then MapLibre gets the URL of the bundled worker file', async () => {
    const { setUpMapLibre, setWorkerUrl } = await load()

    setUpMapLibre()

    expect(workerUrl).toContain('maplibre-gl-worker')
    expect(setWorkerUrl).toHaveBeenCalledExactlyOnceWith(workerUrl)
  })

  it('given a fresh page, when set up, then pmtiles URLs are read with requests to the tile file itself', async () => {
    const fetchMock = vi.fn<typeof fetch>().mockRejectedValue(new Error('no network in tests'))
    vi.stubGlobal('fetch', fetchMock)
    const { setUpMapLibre, addProtocol } = await load()

    setUpMapLibre()

    expect(addProtocol).toHaveBeenCalledExactlyOnceWith('pmtiles', expect.any(Function))
    const [, loadTile] = addProtocol.mock.calls[0]
    const request = { url: 'pmtiles://http://localhost:3000/basemap/tiles.pmtiles', type: 'json' } as const
    await expect(loadTile(request, new AbortController())).rejects.toThrow('no network in tests')
    expect(fetchMock.mock.calls[0][0]).toBe('http://localhost:3000/basemap/tiles.pmtiles')
  })

  it('given a finished setup, when set up again after a second import, then nothing is registered twice', async () => {
    const first = await load()
    const second = await load()

    first.setUpMapLibre()
    second.setUpMapLibre()
    second.setUpMapLibre()

    expect(first.setWorkerUrl).toHaveBeenCalledTimes(1)
    expect(first.addProtocol).toHaveBeenCalledTimes(1)
  })
})
