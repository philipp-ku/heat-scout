import { act, render, screen } from '@testing-library/react'
import type { LayerSpecification, MapOptions, StyleSpecification } from 'maplibre-gl'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { i18n } from '../i18n/i18n.ts'
import { jungfernstieg1, torstrasse1 } from '../test/addressFixtures.ts'
import { type FakeMap, fakeMaps, resetFakeMaps } from '../test/fakeMaplibre.ts'
import {
  areaFills,
  areaTexts,
  berlinTileArea,
  hamburgTileArea,
  isBuildingOutline,
  outlineStyles,
  solid,
} from '../test/heatSupplyMap.ts'
import { baseMapStyle } from './baseMapStyle.ts'
import { HATCH_IMAGE_ID, HEAT_SUPPLY_MIN_ZOOM, HEAT_SUPPLY_SOURCE_ID, heatSupplySource } from './heatSupplyLayers.ts'
import { freeMapPadding } from './mapPadding.ts'
import { setUpMapLibre } from './mapLibreSetup.ts'
import { type MapTarget, targetCamera } from './mapTarget.ts'
import { MapView } from './MapView.tsx'

vi.mock('maplibre-gl', () => import('../test/fakeMaplibre.ts'))
vi.mock('./mapLibreSetup.ts', { spy: true })

const BERLIN_PLAN: MapTarget = { kind: 'plan', city: 'BERLIN' }
const HAMBURG_PLAN: MapTarget = { kind: 'plan', city: 'HAMBURG' }
/** The properties of the map when the page is opened. */
const BERLIN = { city: 'BERLIN', baseYear: 2040, target: BERLIN_PLAN, onAddressSelect: () => {} } as const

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
    render(<MapView {...BERLIN} />)

    expect(fakeMaps).toHaveLength(1)
    expect(fakeMaps[0].options.container).toBe(screen.getByTestId('map'))
    expect(fakeMaps[0].remove).not.toHaveBeenCalled()
  })

  it('given a mounted map, when it unmounts, then it removes the map exactly once', () => {
    const { unmount } = render(<MapView {...BERLIN} />)

    unmount()

    expect(fakeMaps).toHaveLength(1)
    expect(fakeMaps[0].remove).toHaveBeenCalledTimes(1)
  })

  it('given an unmounted map, when it mounts again, then it creates a new map and leaves the old one removed', () => {
    render(<MapView {...BERLIN} />).unmount()

    render(<MapView {...BERLIN} />)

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
    render(<MapView {...BERLIN} />)
    return fakeMaps[0].options as unknown as ReturnType<typeof renderedOptions>
  }

  it('given no map yet, when it mounts, then MapLibre is set up before the map is created', () => {
    const mapsAtSetup: number[] = []
    vi.mocked(setUpMapLibre).mockImplementationOnce(() => {
      mapsAtSetup.push(fakeMaps.length)
    })

    render(<MapView {...BERLIN} />)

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

  it('given any target, when it mounts, then the map cannot leave the surroundings of both cities', () => {
    expect(renderedOptions()).toMatchObject({
      minZoom: 5.5,
      maxBounds: [
        [5.5, 50.5],
        [18, 55.6],
      ],
    })
  })
})

describe('MapView with the credits', () => {
  // Texts that only the credit of one source has; the complete credits are tested in attributions.test.ts.
  const CREDIT_TEXTS = {
    'OpenStreetMap': 'OpenStreetMap',
    'Geoportal / Wärmeplanung': 'Berlin heat plan',
    'Behörde für Umwelt, Klima, Energie und Agrarwirtschaft': 'Hamburg heat plan',
    'Landesbetrieb Geoinformation und Vermessung': 'Hamburg addresses',
  }
  const BERLIN_CREDITS = ['Berlin heat plan', 'OpenStreetMap']
  const HAMBURG_CREDITS = ['Hamburg addresses', 'Hamburg heat plan', 'OpenStreetMap']

  beforeEach(() => {
    resetFakeMaps()
  })

  afterEach(async () => {
    await act(async () => {
      await i18n.changeLanguage('en')
    })
  })

  /** The sources that the map credits, in alphabetical order; a source credited twice is there twice. */
  function creditedSources(map: FakeMap): string[] {
    return map.credits
      .map((credit) => Object.entries(CREDIT_TEXTS).find(([text]) => credit.includes(text))?.[1] ?? credit)
      .toSorted()
  }

  function renderLoadedMap() {
    const view = render(<MapView {...BERLIN} />)
    finishLoading(fakeMaps[0])
    return { ...view, map: fakeMaps[0] }
  }

  it.each([
    { language: 'en', dataset: '>Dataset<' },
    { language: 'de', dataset: '>Datensatz<' },
  ])('given the UI language $language, when the Berlin plan is shown, then OpenStreetMap and Berlin are credited once in this language and never collapse', async ({ language, dataset }) => {
    await act(async () => {
      await i18n.changeLanguage(language)
    })

    const { map } = renderLoadedMap()

    expect(creditedSources(map)).toEqual(BERLIN_CREDITS)
    expect(map.credits.filter((credit) => credit.includes(dataset))).toHaveLength(1)
    expect(map.attributionControls.map(({ options }) => options.compact)).toEqual([false])
  })

  it('given the Berlin plan, when the plan changes to Hamburg and back, then the same map credits only the shown plan', () => {
    const { map, rerender } = renderLoadedMap()

    rerender(<MapView {...BERLIN} city="HAMBURG" />)
    expect(creditedSources(map)).toEqual(HAMBURG_CREDITS)
    expect(map.attributionControls.map(({ options }) => options.compact)).toEqual([false])

    rerender(<MapView {...BERLIN} />)
    expect(creditedSources(map)).toEqual(BERLIN_CREDITS)
    expect(fakeMaps).toEqual([map])
  })

  it('given a map that is still loading, when the plan changes, then the loaded map credits the new plan', () => {
    const { rerender } = render(<MapView {...BERLIN} />)

    rerender(<MapView {...BERLIN} city="HAMBURG" />)
    finishLoading(fakeMaps[0])

    expect(creditedSources(fakeMaps[0])).toEqual(HAMBURG_CREDITS)
  })

  it('given a loaded map, when the language changes, then the new map shows the credits in the new language', async () => {
    renderLoadedMap()

    await act(async () => {
      await i18n.changeLanguage('de')
    })
    const newMap = fakeMaps[fakeMaps.length - 1]
    finishLoading(newMap)

    expect(fakeMaps).toHaveLength(2)
    expect(creditedSources(newMap)).toEqual(BERLIN_CREDITS)
    expect(newMap.credits.filter((credit) => credit.includes('>Datensatz<'))).toHaveLength(1)
  })

  it('given a loaded map, when it unmounts, then the credits are removed without an error', () => {
    const { map, unmount } = renderLoadedMap()

    expect(unmount).not.toThrow()

    expect(map.attributionControls).toEqual([])
  })
})

describe('MapView with the heat supply areas', () => {
  const PLANNED = solid('#ef6c1a', 0.75)
  const EXISTING = solid('#a50f3c', 0.75)

  beforeEach(() => {
    resetFakeMaps()
  })

  function renderLoadedMap() {
    const view = render(<MapView {...BERLIN} />)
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

    rerender(<MapView {...BERLIN} baseYear={2045} />)

    const heatLayers = map.layers.filter(isHeatLayer)
    expect(fakeMaps).toEqual([map])
    expect(map.remove).not.toHaveBeenCalled()
    expect(areaFills(heatLayers, berlinTileArea)).toEqual([EXISTING])
    expect(areaFills(heatLayers, hamburgTileArea)).toEqual([])
    expect(areaTexts(heatLayers, berlinTileArea)).toEqual([])
    expect(map.cameraMoves).toEqual([])
  })

  it('given a map that is still loading, when the year changes, then the loaded map shows the new year', () => {
    const { rerender } = render(<MapView {...BERLIN} />)

    rerender(<MapView {...BERLIN} baseYear={2045} />)
    finishLoading(fakeMaps[0])

    expect(fakeMaps).toHaveLength(1)
    expect(areaFills(fakeMaps[0].layers.filter(isHeatLayer), berlinTileArea)).toEqual([EXISTING])
  })

  it('given a loaded map, when the heat plan changes, then the same map shows only the areas and periods of the new plan', () => {
    const { map, rerender } = renderLoadedMap()

    rerender(<MapView {...BERLIN} city="HAMBURG" />)

    const heatLayers = map.layers.filter(isHeatLayer)
    expect(fakeMaps).toEqual([map])
    expect(areaFills(heatLayers, hamburgTileArea)).toEqual([PLANNED])
    expect(areaTexts(heatLayers, hamburgTileArea).map(({ text }) => text)).toEqual(['until 2030'])
    expect(areaFills(heatLayers, berlinTileArea)).toEqual([])
    expect(areaTexts(heatLayers, berlinTileArea)).toEqual([])
  })
})

describe('MapView with building outlines', () => {
  const STACK = ['base map', 'area fills', 'building outlines', 'area borders', 'labels', 'expected periods']

  beforeEach(() => {
    resetFakeMaps()
  })

  function kindOf(layer: LayerSpecification): string {
    if (isHeatLayer(layer)) {
      return { fill: 'area fills', line: 'area borders', symbol: 'expected periods' }[layer.type as string] ?? layer.type
    }
    if (isBuildingOutline(layer)) {
      return 'building outlines'
    }
    return layer.type === 'symbol' ? 'labels' : 'base map'
  }

  /** The kinds of layers from bottom to top; neighbours of the same kind count as one. */
  function stack(map: FakeMap): string[] {
    return map.layers.map(kindOf).filter((kind, index, kinds) => kind !== kinds[index - 1])
  }

  function renderLoadedMap() {
    const view = render(<MapView {...BERLIN} />)
    finishLoading(fakeMaps[0])
    return { ...view, map: fakeMaps[0] }
  }

  it('given a loaded map, when its layers are read, then the building outlines lie above all area fills and below area borders and labels', () => {
    const { map } = renderLoadedMap()

    expect(stack(map)).toEqual(STACK)
    expect(map.layers.filter(isBuildingOutline)).toHaveLength(1)
  })

  it.each([
    { change: 'year', props: { baseYear: 2045 } },
    { change: 'heat plan', props: { city: 'HAMBURG' } },
  ] as const)('given building outlines, when the $change changes, then the order stays the same with one outline layer', ({ props }) => {
    const { map, rerender } = renderLoadedMap()

    rerender(<MapView {...BERLIN} {...props} />)

    expect(fakeMaps).toEqual([map])
    expect(stack(map)).toEqual(STACK)
    expect(map.layers.filter(isBuildingOutline)).toHaveLength(1)
  })

  it('given heat supply tiles that cannot be loaded, when the error occurs, then buildings still have outlines at street level', () => {
    const { map } = renderLoadedMap()

    act(() => map.fire('error', { sourceId: HEAT_SUPPLY_SOURCE_ID, error: new Error('Failed to fetch') }))

    expect(screen.getByRole('alert')).toBeInTheDocument()
    expect(outlineStyles(map.layers.filter(isBuildingOutline), { kind: 'building' }, 15)).toHaveLength(1)
  })
})

// The size of the page for the camera: jsdom has no layout.
const VIEWPORT = { width: 1280, height: 800 }
const PHONE = { width: 375, height: 700 }

function stubPageSize({ width, height }: typeof VIEWPORT): void {
  vi.stubGlobal('innerWidth', width)
  vi.stubGlobal('innerHeight', height)
  vi.spyOn(Element.prototype, 'clientWidth', 'get').mockReturnValue(width)
  vi.spyOn(Element.prototype, 'clientHeight', 'get').mockReturnValue(height)
}

async function resetPage(): Promise<void> {
  vi.unstubAllGlobals()
  vi.restoreAllMocks()
  await act(async () => {
    await i18n.changeLanguage('en')
  })
}

describe('MapView with a target', () => {
  const TORSTRASSE: MapTarget = { kind: 'address', location: torstrasse1.location }
  const JUNGFERNSTIEG: MapTarget = { kind: 'address', location: jungfernstieg1.location }

  beforeEach(() => {
    resetFakeMaps()
    stubPageSize(VIEWPORT)
  })

  afterEach(resetPage)

  function methods(map: FakeMap): string[] {
    return map.cameraMoves.map(({ method }) => method)
  }

  it.each([
    { name: 'a desktop', viewport: VIEWPORT },
    { name: 'a phone', viewport: PHONE },
  ])('given $name, when the map is created, then it starts at Berlin without an animation and loading does not move it', ({ viewport }) => {
    stubPageSize(viewport)

    render(<MapView {...BERLIN} />)

    const [map] = fakeMaps
    const start = targetCamera(BERLIN_PLAN, viewport, false)
    expect(start.zoom).toBeGreaterThanOrEqual(HEAT_SUPPLY_MIN_ZOOM)
    expect(map.camera).toEqual(start)
    expect(map.startMoves.filter(({ method }) => ['flyTo', 'easeTo', 'panTo'].includes(method))).toEqual([])

    finishLoading(map)

    expect(map.camera).toEqual(start)
    expect(map.cameraMoves).toEqual([])
  })

  it('given a loaded map, when a heat plan becomes the target, then the map flies to it once at a zoom level with areas', () => {
    const { rerender } = render(<MapView {...BERLIN} />)
    const [map] = fakeMaps
    finishLoading(map)

    rerender(<MapView {...BERLIN} city="HAMBURG" target={HAMBURG_PLAN} />)

    expect(fakeMaps).toEqual([map])
    expect(methods(map)).toEqual(['flyTo'])
    expect(map.camera).toEqual(targetCamera(HAMBURG_PLAN, VIEWPORT, false))
    expect(map.getZoom()).toBeGreaterThanOrEqual(HEAT_SUPPLY_MIN_ZOOM)
  })

  it('given a loaded map, when an address becomes the target, then the map flies to it once at street level', () => {
    const { rerender } = render(<MapView {...BERLIN} />)
    const [map] = fakeMaps
    finishLoading(map)

    rerender(<MapView {...BERLIN} city="HAMBURG" target={JUNGFERNSTIEG} location={jungfernstieg1.location} />)

    expect(fakeMaps).toEqual([map])
    expect(methods(map)).toEqual(['flyTo'])
    expect(map.camera).toEqual({
      center: jungfernstieg1.location.coordinates,
      zoom: 15,
      padding: freeMapPadding(VIEWPORT, true),
    })
  })

  it('given a phone with a result, when a heat plan becomes the target, then the space of the result card stays free', () => {
    stubPageSize(PHONE)
    const { rerender } = render(<MapView {...BERLIN} />)
    const [map] = fakeMaps
    finishLoading(map)
    rerender(<MapView {...BERLIN} target={TORSTRASSE} location={torstrasse1.location} />)
    expect(map.camera.padding).toEqual(freeMapPadding(PHONE, true))

    rerender(<MapView {...BERLIN} city="HAMBURG" target={HAMBURG_PLAN} location={torstrasse1.location} />)

    expect(map.camera).toEqual(targetCamera(HAMBURG_PLAN, PHONE, true))
  })

  it('given the view of a heat plan, when the map moves to an address and back to the plan, then the view is the same again', () => {
    const { rerender } = render(<MapView {...BERLIN} />)
    const [map] = fakeMaps
    finishLoading(map)
    const start = map.camera
    rerender(<MapView {...BERLIN} target={TORSTRASSE} location={torstrasse1.location} />)
    expect(map.camera).not.toEqual(start)

    rerender(<MapView {...BERLIN} target={{ ...BERLIN_PLAN }} location={torstrasse1.location} />)

    expect(map.camera).toEqual(start)
    expect(map.cameraMoves).toHaveLength(2)
  })

  it('given an address as target, when the same address is selected again, then the map moves back to it', () => {
    const { rerender } = render(<MapView {...BERLIN} target={TORSTRASSE} location={torstrasse1.location} />)
    const [map] = fakeMaps
    finishLoading(map)
    act(() => map.zoomTo(11))

    rerender(<MapView {...BERLIN} target={{ ...TORSTRASSE }} location={torstrasse1.location} />)

    expect(map.camera.zoom).toBe(15)
    expect(map.cameraMoves).toHaveLength(1)
  })

  it('given a map that is still loading, when the target changes, then the loaded map shows the new target', () => {
    const { rerender } = render(<MapView {...BERLIN} />)

    rerender(<MapView {...BERLIN} city="HAMBURG" target={JUNGFERNSTIEG} location={jungfernstieg1.location} />)
    finishLoading(fakeMaps[0])

    expect(fakeMaps).toHaveLength(1)
    expect(fakeMaps[0].camera).toEqual(targetCamera(JUNGFERNSTIEG, VIEWPORT, true))
  })

  it('given the same target, when year, heat plan and location change, then the map stays where the user moved it', () => {
    const { rerender } = render(<MapView {...BERLIN} />)
    const [map] = fakeMaps
    finishLoading(map)
    act(() => map.zoomTo(12))

    rerender(<MapView {...BERLIN} baseYear={2025} />)
    rerender(<MapView {...BERLIN} city="HAMBURG" />)
    rerender(<MapView {...BERLIN} location={torstrasse1.location} />)
    rerender(<MapView {...BERLIN} />)

    expect(map.cameraMoves).toEqual([])
    expect(map.camera.zoom).toBe(12)
  })

  it('given another target than at the start, when the language changes, then the new map starts at the current target', async () => {
    const { rerender } = render(<MapView {...BERLIN} />)
    finishLoading(fakeMaps[0])
    rerender(<MapView {...BERLIN} city="HAMBURG" target={HAMBURG_PLAN} />)

    await act(async () => {
      await i18n.changeLanguage('de')
    })

    expect(fakeMaps).toHaveLength(2)
    expect(fakeMaps[0].remove).toHaveBeenCalledTimes(1)
    expect(fakeMaps[1].camera).toEqual(targetCamera(HAMBURG_PLAN, VIEWPORT, false))
    finishLoading(fakeMaps[1])
    expect(fakeMaps[1].cameraMoves).toEqual([])
  })

  it('given users who prefer reduced motion, when the target changes, then MapLibre may skip the animation', () => {
    const { rerender } = render(<MapView {...BERLIN} />)
    const [map] = fakeMaps
    finishLoading(map)

    rerender(<MapView {...BERLIN} city="HAMBURG" target={HAMBURG_PLAN} />)
    rerender(<MapView {...BERLIN} target={TORSTRASSE} location={torstrasse1.location} />)

    // MapLibre respects prefers-reduced-motion for every movement that is not marked as essential.
    expect(map.cameraMoves).toHaveLength(2)
    expect(map.cameraMoves.filter(({ options }) => options.essential)).toEqual([])
  })
})

describe('MapView with a location', () => {
  beforeEach(() => {
    resetFakeMaps()
    stubPageSize(VIEWPORT)
  })

  afterEach(resetPage)

  function markerPositions(map: FakeMap) {
    return map.markers.map((marker) => marker.coordinates)
  }

  it('given a loaded map, when only a location is set, then the map marks it and does not move', () => {
    const { rerender } = render(<MapView {...BERLIN} />)
    const [map] = fakeMaps
    finishLoading(map)
    expect(map.markers).toEqual([])

    rerender(<MapView {...BERLIN} location={torstrasse1.location} />)

    expect(fakeMaps).toEqual([map])
    expect(markerPositions(map)).toEqual([torstrasse1.location.coordinates])
    expect(map.cameraMoves).toEqual([])
  })

  it.each([
    { language: 'en', name: 'Selected address' },
    { language: 'de', name: 'Ausgewählte Adresse' },
  ])('given the UI language $language, when a location is marked, then the marker is named "$name"', async ({ language, name }) => {
    await act(async () => {
      await i18n.changeLanguage(language)
    })
    render(<MapView {...BERLIN} location={torstrasse1.location} />)
    finishLoading(fakeMaps[0])

    expect(fakeMaps[0].markers).toHaveLength(1)
    expect(fakeMaps[0].markers[0].getElement()).toHaveAccessibleName(name)
  })

  it('given a location before the map has loaded, when it has loaded, then the location is marked once', () => {
    render(<MapView {...BERLIN} location={torstrasse1.location} />)

    finishLoading(fakeMaps[0])

    expect(markerPositions(fakeMaps[0])).toEqual([torstrasse1.location.coordinates])
  })

  it('given a marked location, when another one is set, then only the new one is marked', () => {
    const { rerender } = render(<MapView {...BERLIN} location={torstrasse1.location} />)
    const [map] = fakeMaps
    finishLoading(map)

    rerender(<MapView {...BERLIN} location={jungfernstieg1.location} />)

    expect(fakeMaps).toEqual([map])
    expect(markerPositions(map)).toEqual([jungfernstieg1.location.coordinates])
  })

  it('given a marked location, when it is cleared, then the marker disappears and the map stays where it is', () => {
    const { rerender } = render(<MapView {...BERLIN} location={torstrasse1.location} />)
    const [map] = fakeMaps
    finishLoading(map)
    expect(map.markers).toHaveLength(1)

    rerender(<MapView {...BERLIN} />)

    expect(map.markers).toEqual([])
    expect(map.cameraMoves).toEqual([])
    expect(fakeMaps).toEqual([map])
  })

  it('given a marked location, when year and heat plan change, then the marker stays', () => {
    const { rerender } = render(<MapView {...BERLIN} location={torstrasse1.location} />)
    const [map] = fakeMaps
    finishLoading(map)

    rerender(<MapView {...BERLIN} baseYear={2025} location={torstrasse1.location} />)
    rerender(<MapView {...BERLIN} city="HAMBURG" target={HAMBURG_PLAN} location={torstrasse1.location} />)

    expect(markerPositions(map)).toEqual([torstrasse1.location.coordinates])
  })

  it('given a marked location, when the map unmounts, then the map is removed once without an error', () => {
    const { unmount } = render(<MapView {...BERLIN} location={torstrasse1.location} />)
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
  const ZOOM_HINT = 'Please zoom in to see the areas of the heat plan.'
  const ERROR_MESSAGE = 'The areas of the heat plan could not be loaded. Please move the map or try again later.'

  beforeEach(() => {
    resetFakeMaps()
  })

  afterEach(async () => {
    await act(async () => {
      await i18n.changeLanguage('en')
    })
  })

  function renderLoadedMap(): FakeMap {
    render(<MapView {...BERLIN} />)
    finishLoading(fakeMaps[0])
    return fakeMaps[0]
  }

  /** To a level without heat supply areas. */
  function zoomOut(map: FakeMap): void {
    act(() => map.zoomTo(8))
  }

  function failSource(map: FakeMap, sourceId?: string): void {
    act(() => map.fire('error', { sourceId, error: new Error('Failed to fetch') }))
  }

  it.each([BERLIN_PLAN, HAMBURG_PLAN])('given the start view of $city, when the map is shown, then there is no hint to zoom in', (target) => {
    render(<MapView {...BERLIN} city={target.kind === 'plan' ? target.city : 'BERLIN'} target={target} />)
    finishLoading(fakeMaps[0])

    expect(fakeMaps[0].getZoom()).toBeGreaterThanOrEqual(HEAT_SUPPLY_MIN_ZOOM)
    expect(screen.queryByText(ZOOM_HINT)).not.toBeInTheDocument()
  })

  it('given a map that the user zoomed out, when a heat plan becomes the target, then the hint disappears', () => {
    const { rerender } = render(<MapView {...BERLIN} />)
    finishLoading(fakeMaps[0])
    act(() => fakeMaps[0].zoomTo(7))
    expect(screen.getByRole('status')).toHaveTextContent(ZOOM_HINT)

    rerender(<MapView {...BERLIN} city="HAMBURG" target={HAMBURG_PLAN} />)

    expect(screen.queryByText(ZOOM_HINT)).not.toBeInTheDocument()
  })

  it('given a loaded map, when the user zooms out below level 9 and in again, then it is only shown below level 9', () => {
    const map = renderLoadedMap()

    act(() => map.zoomTo(8.9))
    expect(screen.getByText(ZOOM_HINT)).toBeInTheDocument()

    act(() => map.zoomTo(9))
    expect(screen.queryByText(ZOOM_HINT)).not.toBeInTheDocument()

    act(() => map.zoomTo(8))
    expect(screen.getByText(ZOOM_HINT)).toBeInTheDocument()
  })

  it('given a flight between the cities, when it passes low zoom levels, then the hint does not appear on the way', () => {
    const map = renderLoadedMap()

    act(() => map.flyThroughZoom(7))
    expect(screen.queryByText(ZOOM_HINT)).not.toBeInTheDocument()

    act(() => map.zoomTo(9))
    expect(screen.queryByText(ZOOM_HINT)).not.toBeInTheDocument()
  })

  it('given a flight at a low zoom level, when another flight interrupts it, then the hint does not appear', () => {
    const map = renderLoadedMap()

    act(() => {
      map.flyThroughZoom(7)
      // MapLibre ends the running flight at its current zoom level before it starts the next one.
      map.fire('zoomend')
      map.fire('zoomstart')
    })

    expect(screen.queryByText(ZOOM_HINT)).not.toBeInTheDocument()
  })

  it('given the hint, when the user keeps zooming by hand, then it stays', () => {
    const map = renderLoadedMap()
    zoomOut(map)

    act(() => map.fire('zoomstart', { originalEvent: new WheelEvent('wheel') }))

    expect(screen.getByText(ZOOM_HINT)).toBeInTheDocument()
  })

  it('given heat tiles that cannot be loaded, when the error occurs, then a message replaces the zoom hint', () => {
    const map = renderLoadedMap()
    zoomOut(map)
    expect(screen.getByRole('status')).toHaveTextContent(ZOOM_HINT)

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

    function tileId(x: number) {
      return { z: 14, x, y: 5371 }
    }

    function failTile(map: FakeMap, x: number): void {
      const tile = { tileID: { canonical: tileId(x) } }
      act(() => map.fire('error', { sourceId: HEAT_SUPPLY_SOURCE_ID, tile, error: new Error('503') }))
    }

    /** One request for all of these tiles. */
    function refreshOf(...columns: number[]) {
      return { sourceId: HEAT_SUPPLY_SOURCE_ID, tiles: columns.map(tileId) }
    }

    it('given no error, when the user moves the map, then the tiles are not loaded again', () => {
      const map = renderLoadedMap()

      endMove(map)
      becomeIdle(map)

      expect(map.sourceReloads).toEqual([])
    })

    it('given the message, when the user moves the map and the tiles load, then they are requested once and the message disappears', () => {
      const map = renderLoadedMap()
      zoomOut(map)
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
      failTile(map, 8801)
      failTile(map, 8802)

      endMove(map)
      expect(map.tileRefreshes).toEqual([refreshOf(8801, 8802)])
      expect(map.sourceReloads).toEqual([])
      expect(screen.getByRole('alert')).toHaveTextContent(ERROR_MESSAGE)

      failTile(map, 8802)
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

    it('given a tile that failed after the movement, when the map becomes idle, then it is requested once more and the message disappears', () => {
      const map = renderLoadedMap()
      failTile(map, 8801)
      endMove(map)
      failTile(map, 8802)
      expect(map.tileRefreshes).toEqual([refreshOf(8801)])

      becomeIdle(map)
      expect(map.tileRefreshes).toEqual([refreshOf(8801), refreshOf(8802)])
      expect(screen.getByRole('alert')).toHaveTextContent(ERROR_MESSAGE)

      becomeIdle(map)
      expect(map.tileRefreshes).toHaveLength(2)
      expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    })

    it('given several tiles that failed after the movement, when the map becomes idle, then one request contains all of them', () => {
      const map = renderLoadedMap()
      failTile(map, 8801)
      endMove(map)
      failTile(map, 8802)
      failTile(map, 8803)

      becomeIdle(map)

      expect(map.tileRefreshes).toEqual([refreshOf(8801), refreshOf(8802, 8803)])
    })

    it('given an additional attempt that fails, when the map becomes idle, then the message stays and only the next movement requests the tile', () => {
      const map = renderLoadedMap()
      failTile(map, 8801)
      endMove(map)
      failTile(map, 8802)
      becomeIdle(map)
      failTile(map, 8802)

      becomeIdle(map)
      becomeIdle(map)
      expect(map.tileRefreshes).toEqual([refreshOf(8801), refreshOf(8802)])
      expect(screen.getByRole('alert')).toHaveTextContent(ERROR_MESSAGE)

      endMove(map)
      expect(map.tileRefreshes).toEqual([refreshOf(8801), refreshOf(8802), refreshOf(8802)])
    })

    it('given a tile that failed again after the movement, when the map becomes idle, then it is not requested again', () => {
      const map = renderLoadedMap()
      failTile(map, 8801)
      endMove(map)
      failTile(map, 8801)

      becomeIdle(map)

      expect(map.tileRefreshes).toEqual([refreshOf(8801)])
      expect(screen.getByRole('alert')).toHaveTextContent(ERROR_MESSAGE)
    })

    it('given one tile that failed again and one that failed late, when the late one loads, then the message stays for the other one', () => {
      const map = renderLoadedMap()
      failTile(map, 8801)
      endMove(map)
      failTile(map, 8801)
      failTile(map, 8802)

      becomeIdle(map)
      expect(map.tileRefreshes).toEqual([refreshOf(8801), refreshOf(8802)])

      becomeIdle(map)
      expect(screen.getByRole('alert')).toHaveTextContent(ERROR_MESSAGE)

      endMove(map)
      expect(map.tileRefreshes).toEqual([refreshOf(8801), refreshOf(8802), refreshOf(8801)])
    })

    it('given a tile that failed without a movement, when the map becomes idle, then it is not requested again', () => {
      const map = renderLoadedMap()
      failTile(map, 8801)

      becomeIdle(map)

      expect(map.tileRefreshes).toEqual([])
      expect(screen.getByRole('alert')).toHaveTextContent(ERROR_MESSAGE)
    })

    it('given no failure before the movement, when a tile fails after it, then it is only requested again by the next movement', () => {
      const map = renderLoadedMap()
      endMove(map)
      failTile(map, 8801)

      becomeIdle(map)
      expect(map.tileRefreshes).toEqual([])
      expect(screen.getByRole('alert')).toHaveTextContent(ERROR_MESSAGE)

      endMove(map)
      expect(map.tileRefreshes).toEqual([refreshOf(8801)])
    })

    it('given a description of the tiles that failed after the movement, when the map becomes idle, then it is not requested again', () => {
      const map = renderLoadedMap()
      failSource(map, HEAT_SUPPLY_SOURCE_ID)
      endMove(map)
      failSource(map, HEAT_SUPPLY_SOURCE_ID)

      becomeIdle(map)

      expect(map.sourceReloads).toEqual([RELOAD])
      expect(map.tileRefreshes).toEqual([])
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
    zoomOut(map)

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
    zoomOut(map)
    expect(screen.getByRole('status')).toHaveTextContent('Bitte näher heranzoomen, um die Gebiete des Wärmeplans zu sehen.')

    failSource(map, HEAT_SUPPLY_SOURCE_ID)

    expect(screen.getByRole('alert')).toHaveTextContent('Die Gebiete des Wärmeplans konnten nicht geladen werden. Bitte die Karte bewegen oder es später noch einmal versuchen.')
  })
})
