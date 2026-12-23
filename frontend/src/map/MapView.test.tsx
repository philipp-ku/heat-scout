import { act, render, screen } from '@testing-library/react'
import type { LayerSpecification, MapOptions, StyleSpecification, VectorSourceSpecification } from 'maplibre-gl'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { i18n } from '../i18n/i18n.ts'
import { jungfernstieg1, torstrasse1 } from '../test/addressFixtures.ts'
import { type FakeMap, fakeMaps, lngLat, resetFakeMaps } from '../test/fakeMaplibre.ts'
import { areaFills, areaTexts, berlinTileArea, HATCHED, hamburgTileArea, solid } from '../test/heatSupplyMap.ts'
import { attributionHtml } from './attributions.ts'
import { baseMapStyle } from './baseMapStyle.ts'
import { HATCH_IMAGE_ID, HEAT_SUPPLY_SOURCE_ID, heatSupplySource } from './heatSupplyLayers.ts'
import { freeMapPadding } from './mapPadding.ts'
import { setUpMapLibre } from './mapLibreSetup.ts'
import { MapView } from './MapView.tsx'

vi.mock('maplibre-gl', () => import('../test/fakeMaplibre.ts'))
vi.mock('./mapLibreSetup.ts', { spy: true })

function isHeatLayer(layer: LayerSpecification): boolean {
  return 'source' in layer && layer.source === HEAT_SUPPLY_SOURCE_ID
}

function baseMapLayers(layers: readonly LayerSpecification[]): LayerSpecification[] {
  return layers.filter((layer) => !isHeatLayer(layer))
}

function finishLoading(map: FakeMap): void {
  act(() => map.finishLoading())
}

describe('MapView', () => {
  beforeEach(() => {
    resetFakeMaps()
  })

  it('given no map, when it mounts, then it creates exactly one MapLibre map in its container element', () => {
    render(<MapView baseYear={2040} />)

    expect(fakeMaps).toHaveLength(1)
    expect(fakeMaps[0].options.container).toBe(screen.getByTestId('map'))
    expect(fakeMaps[0].remove).not.toHaveBeenCalled()
  })

  it('given a mounted map, when it unmounts, then it removes the map exactly once', () => {
    const { unmount } = render(<MapView baseYear={2040} />)

    unmount()

    expect(fakeMaps).toHaveLength(1)
    expect(fakeMaps[0].remove).toHaveBeenCalledTimes(1)
  })

  it('given an unmounted map, when it mounts again, then it creates a new map and leaves the old one removed', () => {
    render(<MapView baseYear={2040} />).unmount()

    render(<MapView baseYear={2040} />)

    expect(fakeMaps).toHaveLength(2)
    const [first, second] = fakeMaps
    expect(second).not.toBe(first)
    expect(first.remove).toHaveBeenCalledTimes(1)
    expect(second.remove).not.toHaveBeenCalled()
    expect(second.options.container).toBe(screen.getByTestId('map'))
  })
})

describe('MapView with the base map', () => {
  beforeEach(() => {
    resetFakeMaps()
    vi.mocked(setUpMapLibre).mockClear()
  })

  afterEach(async () => {
    await act(async () => {
      await i18n.changeLanguage('en')
    })
  })

  function renderedOptions(): Omit<MapOptions, 'style'> & { style: StyleSpecification } {
    render(<MapView baseYear={2040} />)
    return fakeMaps[0].options as unknown as ReturnType<typeof renderedOptions>
  }

  it('given no map yet, when it mounts, then MapLibre is set up before the map is created', () => {
    const mapsAtSetup: number[] = []
    vi.mocked(setUpMapLibre).mockImplementationOnce(() => {
      mapsAtSetup.push(fakeMaps.length)
    })

    render(<MapView baseYear={2040} />)

    expect(mapsAtSetup).toEqual([0])
    expect(fakeMaps).toHaveLength(1)
  })

  it('given the page origin, when it mounts, then the map loads tiles, glyphs and sprite from this origin', () => {
    const { style } = renderedOptions()

    expect(style.sources.protomaps).toMatchObject({
      url: `pmtiles://${window.location.origin}/basemap/tiles.pmtiles`,
    })
    expect(style.glyphs).toBe(`${window.location.origin}/basemap/fonts/{fontstack}/{range}.pbf`)
    expect(style.sprite).toBe(`${window.location.origin}/basemap/sprites/light`)
  })

  it.each(['en', 'de'] as const)('given the UI language %s, when it mounts, then the map labels use it', async (language) => {
    await act(async () => {
      await i18n.changeLanguage(language)
    })

    const { style } = renderedOptions()

    expect(baseMapLayers(style.layers)).not.toHaveLength(0)
    expect(baseMapLayers(style.layers)).toEqual(baseMapStyle(window.location.origin, language).layers)
  })

  it.each(['en', 'de'] as const)(
    'given the UI language %s, when it mounts, then every credit is passed exactly once and never collapses',
    async (language) => {
      await act(async () => {
        await i18n.changeLanguage(language)
      })

      const { attributionControl, style } = renderedOptions()

      expect(attributionControl).toMatchObject({ compact: false })
      // The OpenStreetMap credit may be passed as attribution of the source, which replaces the
      // one in the metadata of the tile file.
      const custom = attributionControl ? attributionControl.customAttribution : undefined
      const source = style.sources.protomaps as VectorSourceSpecification | undefined
      const shown = [source?.attribution, custom].flat().filter((credit) => credit !== undefined)
      expect(shown).toHaveLength(3)
      expect(new Set(shown)).toEqual(new Set(attributionHtml(i18n.t)))
    },
  )

  it('given the start view, when it mounts, then it shows both cities and cannot leave their surroundings', () => {
    const options = renderedOptions()

    expect(options).toMatchObject({
      bounds: [
        [9.65, 52.3],
        [13.85, 53.8],
      ],
      fitBoundsOptions: { padding: expect.anything() },
      minZoom: 5.5,
      maxBounds: [
        [5.5, 50.5],
        [18, 55.6],
      ],
    })
  })
})

describe('MapView with the heat supply areas', () => {
  const PLANNED = solid('#ef6c1a', 0.75)
  const EXISTING = solid('#a50f3c', 0.75)

  beforeEach(() => {
    resetFakeMaps()
  })

  function renderLoadedMap() {
    const view = render(<MapView baseYear={2040} />)
    finishLoading(fakeMaps[0])
    return { ...view, map: fakeMaps[0] }
  }

  it('given a loaded map, when it is shown, then it has the heat tiles, the areas of the year and the hatch image', () => {
    const { map } = renderLoadedMap()

    expect(map.sources[HEAT_SUPPLY_SOURCE_ID]).toEqual(heatSupplySource(window.location.origin))
    expect(areaFills(map.layers.filter(isHeatLayer), berlinTileArea)).toEqual([PLANNED])
    expect(map.hasImage(HATCH_IMAGE_ID)).toBe(true)
  })

  it('given a loaded map, when its layers are read, then the areas lie below the base map labels and the periods above the areas', () => {
    const { map } = renderLoadedMap()

    const areas = map.layers.filter((layer) => isHeatLayer(layer) && layer.type !== 'symbol')
    const periods = map.layers.filter((layer) => isHeatLayer(layer) && layer.type === 'symbol')
    const positions = (layers: LayerSpecification[]) => layers.map((layer) => map.layers.indexOf(layer))
    const firstLabel = map.layers.findIndex((layer) => !isHeatLayer(layer) && layer.type === 'symbol')
    expect(areas).not.toHaveLength(0)
    expect(periods).not.toHaveLength(0)
    expect(Math.max(...positions(areas))).toBeLessThan(firstLabel)
    expect(Math.min(...positions(periods))).toBeGreaterThan(Math.max(...positions(areas)))
    expect(baseMapLayers(map.layers)).toEqual(baseMapStyle(window.location.origin, 'en').layers)
  })

  it('given a loaded map, when the year changes, then the same map shows the areas and periods of the new year', () => {
    const { map, rerender } = renderLoadedMap()
    expect(areaTexts(map.layers.filter(isHeatLayer), berlinTileArea).map(({ text }) => text)).toEqual(['2035–2040'])

    rerender(<MapView baseYear={2045} />)

    const heatLayers = map.layers.filter(isHeatLayer)
    expect(fakeMaps).toEqual([map])
    expect(map.remove).not.toHaveBeenCalled()
    expect(areaFills(heatLayers, berlinTileArea)).toEqual([EXISTING])
    expect(areaFills(heatLayers, hamburgTileArea)).toEqual([HATCHED])
    expect(areaTexts(heatLayers, berlinTileArea)).toEqual([])
    expect(map.cameraMoves).toEqual([])
  })

  it('given a map that is still loading, when the year changes, then the loaded map shows the new year', () => {
    const { rerender } = render(<MapView baseYear={2040} />)

    rerender(<MapView baseYear={2045} />)
    finishLoading(fakeMaps[0])

    expect(fakeMaps).toHaveLength(1)
    expect(areaFills(fakeMaps[0].layers.filter(isHeatLayer), berlinTileArea)).toEqual([EXISTING])
  })
})

describe('MapView with a location', () => {
  const VIEWPORT = { width: 1280, height: 800 }

  beforeEach(() => {
    resetFakeMaps()
    // jsdom has no layout: the page and the full-screen map get the size of the viewport.
    vi.stubGlobal('innerWidth', VIEWPORT.width)
    vi.stubGlobal('innerHeight', VIEWPORT.height)
    vi.spyOn(Element.prototype, 'clientWidth', 'get').mockReturnValue(VIEWPORT.width)
    vi.spyOn(Element.prototype, 'clientHeight', 'get').mockReturnValue(VIEWPORT.height)
  })

  afterEach(async () => {
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
    await act(async () => {
      await i18n.changeLanguage('en')
    })
  })

  function markerPositions(map: FakeMap) {
    return map.markers.map((marker) => marker.coordinates)
  }

  function flightTargets(map: FakeMap) {
    return map.cameraMoves.map(({ method, options }) => ({ method, center: options.center && lngLat(options.center) }))
  }

  it('given a loaded map, when a location is set, then the map flies to it and marks it', () => {
    const { rerender } = render(<MapView baseYear={2040} />)
    const [map] = fakeMaps
    finishLoading(map)
    expect(map.markers).toEqual([])
    expect(map.cameraMoves).toEqual([])

    rerender(<MapView baseYear={2040} location={torstrasse1.location} />)

    expect(fakeMaps).toEqual([map])
    expect(markerPositions(map)).toEqual([torstrasse1.location.coordinates])
    expect(flightTargets(map)).toEqual([{ method: 'flyTo', center: torstrasse1.location.coordinates }])
    expect(map.cameraMoves[0].options).toMatchObject({ zoom: 15, padding: freeMapPadding(VIEWPORT) })
    expect(freeMapPadding(VIEWPORT).left).toBeGreaterThan(0)
  })

  it.each([
    { language: 'en', name: 'Selected address' },
    { language: 'de', name: 'Ausgewählte Adresse' },
  ])('given the UI language $language, when a location is marked, then the marker is named "$name"', async ({ language, name }) => {
    await act(async () => {
      await i18n.changeLanguage(language)
    })
    render(<MapView baseYear={2040} location={torstrasse1.location} />)
    finishLoading(fakeMaps[0])

    expect(fakeMaps[0].markers).toHaveLength(1)
    expect(fakeMaps[0].markers[0].getElement()).toHaveAccessibleName(name)
  })

  it('given a location before the map has loaded, when it has loaded, then the location is centred and marked once', () => {
    render(<MapView baseYear={2040} location={torstrasse1.location} />)

    finishLoading(fakeMaps[0])

    expect(markerPositions(fakeMaps[0])).toEqual([torstrasse1.location.coordinates])
    expect(flightTargets(fakeMaps[0])).toEqual([{ method: 'flyTo', center: torstrasse1.location.coordinates }])
  })

  it('given a marked location, when another one is set, then only the new one is marked and the map flies there', () => {
    const { rerender } = render(<MapView baseYear={2040} location={torstrasse1.location} />)
    const [map] = fakeMaps
    finishLoading(map)

    rerender(<MapView baseYear={2040} location={jungfernstieg1.location} />)

    expect(fakeMaps).toEqual([map])
    expect(markerPositions(map)).toEqual([jungfernstieg1.location.coordinates])
    expect(flightTargets(map).at(-1)).toEqual({ method: 'flyTo', center: jungfernstieg1.location.coordinates })
    expect(map.cameraMoves).toHaveLength(2)
  })

  it('given a marked location, when it is cleared, then the marker disappears and the map stays where it is', () => {
    const { rerender } = render(<MapView baseYear={2040} location={torstrasse1.location} />)
    const [map] = fakeMaps
    finishLoading(map)
    expect(map.markers).toHaveLength(1)

    rerender(<MapView baseYear={2040} />)

    expect(map.markers).toEqual([])
    expect(map.cameraMoves).toHaveLength(1)
    expect(fakeMaps).toEqual([map])
  })

  it('given a marked location, when the year changes, then marker and view stay as they are', () => {
    const { rerender } = render(<MapView baseYear={2040} location={torstrasse1.location} />)
    const [map] = fakeMaps
    finishLoading(map)

    rerender(<MapView baseYear={2025} location={torstrasse1.location} />)

    expect(markerPositions(map)).toEqual([torstrasse1.location.coordinates])
    expect(map.cameraMoves).toHaveLength(1)
  })

  it('given users who prefer reduced motion, when the map moves, then MapLibre may skip the animation', () => {
    render(<MapView baseYear={2040} location={torstrasse1.location} />)
    finishLoading(fakeMaps[0])

    // MapLibre respects prefers-reduced-motion for every movement that is not marked as essential.
    expect(fakeMaps[0].cameraMoves).toHaveLength(1)
    expect(fakeMaps[0].cameraMoves[0].options.essential).not.toBe(true)
  })

  it('given a marked location, when the map unmounts, then the map is removed once without an error', () => {
    const { unmount } = render(<MapView baseYear={2040} location={torstrasse1.location} />)
    const [map] = fakeMaps
    finishLoading(map)
    const marker = map.markers[0]?.getElement()
    expect(marker).toBeInTheDocument()

    expect(unmount).not.toThrow()

    expect(map.remove).toHaveBeenCalledTimes(1)
    expect(marker).not.toBeInTheDocument()
  })
})

describe('MapView messages', () => {
  const ZOOM_HINT = 'Zoom in to see the heat supply areas.'
  const ERROR_MESSAGE = 'The heat supply areas could not be loaded.'

  beforeEach(() => {
    resetFakeMaps()
  })

  afterEach(async () => {
    await act(async () => {
      await i18n.changeLanguage('en')
    })
  })

  function renderLoadedMap(): FakeMap {
    render(<MapView baseYear={2040} />)
    finishLoading(fakeMaps[0])
    return fakeMaps[0]
  }

  function failSource(map: FakeMap, sourceId?: string): void {
    act(() => map.fire('error', { sourceId, error: new Error('Failed to fetch') }))
  }

  it('given the start view, when the map is shown, then a hint tells the user to zoom in', () => {
    renderLoadedMap()

    expect(screen.getByRole('status')).toHaveTextContent(ZOOM_HINT)
  })

  it('given the hint, when the user zooms in to level 9 and out again, then it is only shown below level 9', () => {
    const map = renderLoadedMap()

    act(() => map.zoomTo(8.9))
    expect(screen.getByText(ZOOM_HINT)).toBeInTheDocument()

    act(() => map.zoomTo(9))
    expect(screen.queryByText(ZOOM_HINT)).not.toBeInTheDocument()

    act(() => map.zoomTo(8))
    expect(screen.getByText(ZOOM_HINT)).toBeInTheDocument()
  })

  it('given heat tiles that cannot be loaded, when the error occurs, then a message replaces the zoom hint', () => {
    const map = renderLoadedMap()

    failSource(map, HEAT_SUPPLY_SOURCE_ID)

    expect(screen.getByRole('alert')).toHaveTextContent(ERROR_MESSAGE)
    expect(screen.queryByText(ZOOM_HINT)).not.toBeInTheDocument()
    expect(fakeMaps).toEqual([map])
    expect(map.remove).not.toHaveBeenCalled()
  })

  describe('after heat tiles could not be loaded', () => {
    const RELOAD = { sourceId: HEAT_SUPPLY_SOURCE_ID, url: `${window.location.origin}/api/v1/heat-supply-tiles/tilejson.json` }

    function endMove(map: FakeMap): void {
      act(() => map.endMove())
    }

    function becomeIdle(map: FakeMap): void {
      act(() => map.fire('idle'))
    }

    it('given no error, when the user moves the map, then the tiles are not loaded again', () => {
      const map = renderLoadedMap()

      endMove(map)
      becomeIdle(map)

      expect(map.sourceReloads).toEqual([])
    })

    it('given the message, when the user moves the map and the tiles load, then they are requested once and the message disappears', () => {
      const map = renderLoadedMap()
      failSource(map, HEAT_SUPPLY_SOURCE_ID)
      expect(map.sourceReloads).toEqual([])

      endMove(map)
      endMove(map)
      expect(map.sourceReloads).toEqual([RELOAD])
      expect(screen.getByRole('alert')).toHaveTextContent(ERROR_MESSAGE)

      becomeIdle(map)
      expect(screen.queryByRole('alert')).not.toBeInTheDocument()
      expect(screen.getByRole('status')).toHaveTextContent(ZOOM_HINT)

      endMove(map)
      expect(map.sourceReloads).toEqual([RELOAD])
    })

    it('given tiles that failed, when the user moves the map, then only these tiles are requested again', () => {
      const map = renderLoadedMap()
      const failTile = (x: number) => {
        const tile = { tileID: { canonical: { z: 14, x, y: 5371 } } }
        act(() => map.fire('error', { sourceId: HEAT_SUPPLY_SOURCE_ID, tile, error: new Error('503') }))
      }
      failTile(8801)
      failTile(8802)

      endMove(map)
      const tiles = [8801, 8802].map((x) => ({ z: 14, x, y: 5371 }))
      expect(map.tileRefreshes).toEqual([{ sourceId: HEAT_SUPPLY_SOURCE_ID, tiles }])
      expect(map.sourceReloads).toEqual([])
      expect(screen.getByRole('alert')).toHaveTextContent(ERROR_MESSAGE)

      failTile(8802)
      endMove(map)
      expect(map.tileRefreshes[1]?.tiles).toEqual([{ z: 14, x: 8802, y: 5371 }])
      becomeIdle(map)
      expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    })

    it('given the message, when the retry fails as well, then it stays until a later retry succeeds', () => {
      const map = renderLoadedMap()
      failSource(map, HEAT_SUPPLY_SOURCE_ID)

      endMove(map)
      failSource(map, HEAT_SUPPLY_SOURCE_ID)
      becomeIdle(map)
      expect(screen.getByRole('alert')).toHaveTextContent(ERROR_MESSAGE)

      endMove(map)
      expect(map.sourceReloads).toEqual([RELOAD, RELOAD])
      becomeIdle(map)
      expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    })

    it('given the message, when the map becomes idle without a retry, then the message stays', () => {
      const map = renderLoadedMap()
      failSource(map, HEAT_SUPPLY_SOURCE_ID)

      becomeIdle(map)

      expect(screen.getByRole('alert')).toHaveTextContent(ERROR_MESSAGE)
    })

    it('given errors of another source, when the user moves the map, then they neither cause nor spoil a retry', () => {
      const log = vi.spyOn(console, 'error').mockImplementation(() => {})
      const map = renderLoadedMap()

      failSource(map, 'protomaps')
      endMove(map)
      expect(map.sourceReloads).toEqual([])

      failSource(map, HEAT_SUPPLY_SOURCE_ID)
      endMove(map)
      failSource(map, 'protomaps')
      becomeIdle(map)
      log.mockRestore()

      expect(map.sourceReloads).toEqual([RELOAD])
      expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    })
  })

  it.each(['protomaps', undefined])('given an error of the source %s, when it occurs, then it is logged without a message about the areas', (sourceId) => {
    const map = renderLoadedMap()

    const log = vi.spyOn(console, 'error').mockImplementation(() => {})

    failSource(map, sourceId)

    // MapLibre only logs errors itself while nobody listens to them.
    expect(log).toHaveBeenCalledWith(expect.objectContaining({ message: 'Failed to fetch' }))
    log.mockRestore()

    expect(screen.queryByText(ERROR_MESSAGE)).not.toBeInTheDocument()
    expect(screen.getByText(ZOOM_HINT)).toBeInTheDocument()
  })

  it('given German as language, when hint and error are shown, then both are German', async () => {
    await act(async () => {
      await i18n.changeLanguage('de')
    })
    const map = renderLoadedMap()
    expect(screen.getByRole('status')).toHaveTextContent('Bitte zoomen Sie näher heran, um die Wärmegebiete zu sehen.')

    failSource(map, HEAT_SUPPLY_SOURCE_ID)

    expect(screen.getByRole('alert')).toHaveTextContent('Die Wärmegebiete konnten nicht geladen werden.')
  })
})
