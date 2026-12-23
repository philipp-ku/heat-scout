import { act, render, screen } from '@testing-library/react'
import type { MapOptions, StyleSpecification, VectorSourceSpecification } from 'maplibre-gl'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { i18n } from '../i18n/i18n.ts'
import { fakeMaps, resetFakeMaps } from '../test/fakeMaplibre.ts'
import { attributionHtml } from './attributions.ts'
import { baseMapStyle } from './baseMapStyle.ts'
import { setUpMapLibre } from './mapLibreSetup.ts'
import { MapView } from './MapView.tsx'

vi.mock('maplibre-gl', () => import('../test/fakeMaplibre.ts'))
vi.mock('./mapLibreSetup.ts', { spy: true })

describe('MapView', () => {
  beforeEach(() => {
    resetFakeMaps()
  })

  it('given no map, when it mounts, then it creates exactly one MapLibre map in its container element', () => {
    render(<MapView />)

    expect(fakeMaps).toHaveLength(1)
    expect(fakeMaps[0].options.container).toBe(screen.getByTestId('map'))
    expect(fakeMaps[0].remove).not.toHaveBeenCalled()
  })

  it('given a mounted map, when it unmounts, then it removes the map exactly once', () => {
    const { unmount } = render(<MapView />)

    unmount()

    expect(fakeMaps).toHaveLength(1)
    expect(fakeMaps[0].remove).toHaveBeenCalledTimes(1)
  })

  it('given an unmounted map, when it mounts again, then it creates a new map and leaves the old one removed', () => {
    render(<MapView />).unmount()

    render(<MapView />)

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
    render(<MapView />)
    return fakeMaps[0].options as unknown as ReturnType<typeof renderedOptions>
  }

  it('given no map yet, when it mounts, then MapLibre is set up before the map is created', () => {
    const mapsAtSetup: number[] = []
    vi.mocked(setUpMapLibre).mockImplementationOnce(() => {
      mapsAtSetup.push(fakeMaps.length)
    })

    render(<MapView />)

    expect(mapsAtSetup).toEqual([0])
    expect(fakeMaps).toHaveLength(1)
  })

  it('given the page origin, when it mounts, then the map loads tiles, glyphs and sprite from this origin', () => {
    const { style } = renderedOptions()

    expect(style.sources.protomaps).toMatchObject({
      url: `pmtiles://${window.location.origin}/basemap/tiles.pmtiles`,
    })
    expect(style.glyphs).toBe(`${window.location.origin}/basemap/fonts/{fontstack}/{range}.pbf`)
    expect(style.sprite).toBe(`${window.location.origin}/basemap/sprites/white`)
  })

  it.each(['en', 'de'] as const)('given the UI language %s, when it mounts, then the map labels use it', async (language) => {
    await act(async () => {
      await i18n.changeLanguage(language)
    })

    const { style } = renderedOptions()

    expect(style.layers).not.toHaveLength(0)
    expect(style.layers).toEqual(baseMapStyle(window.location.origin, language).layers)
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
      minZoom: 6,
      maxBounds: [
        [5.5, 50.5],
        [18, 55.6],
      ],
    })
  })
})
