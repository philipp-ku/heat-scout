import { namedFlavor } from '@protomaps/basemaps'
import type { StyleSpecification } from 'maplibre-gl'
import { describe, expect, it } from 'vitest'
import { SUPPORTED_LANGUAGES } from '../i18n/languages.ts'
import { baseMapStyle } from './baseMapStyle.ts'

const ORIGIN = 'https://heatscout.example'

const GLYPH_RANGES = ['0-255', '256-511', '512-767', '768-1023', '1024-1279', '7680-7935', '8192-8447']

// Only the paths are used; the glyph files are not loaded.
const committedGlyphs = Object.keys(import.meta.glob('/public/basemap/fonts/*/*.pbf'))

/** All URLs of the style without the pmtiles prefix; links in attribution texts load nothing. */
function resourceUrls(style: StyleSpecification): string[] {
  const urls: string[] = []
  JSON.stringify(style, (key, value: unknown) => {
    if (key === 'attribution') {
      return undefined
    }
    if (typeof value === 'string' && value.includes('://')) {
      urls.push(value.replace(/^pmtiles:\/\//, ''))
    }
    return value
  })
  return urls
}

function layoutValues(style: StyleSpecification, property: 'text-font' | 'text-field'): unknown[] {
  return style.layers.flatMap((layer) => {
    const layout: Record<string, unknown> = { ...layer.layout }
    return layout[property] === undefined ? [] : [layout[property]]
  })
}

/** Font stacks of a text-font value: a plain list of names or an expression with literal lists. */
function fontStacks(value: unknown): string[] {
  if (!Array.isArray(value)) {
    return []
  }
  if (value[0] === 'literal') {
    return [(value[1] as string[]).join(',')]
  }
  const isFontList = value.every((name) => typeof name === 'string' && name.startsWith('Noto '))
  return isFontList ? [value.join(',')] : value.flatMap(fontStacks)
}

describe('baseMapStyle', () => {
  it('given an origin, when the style is built, then tiles, glyphs and sprite are the self-hosted files', () => {
    const style = baseMapStyle(ORIGIN, 'en')

    expect(style.sources).toEqual({
      protomaps: expect.objectContaining({ type: 'vector', url: `pmtiles://${ORIGIN}/basemap/tiles.pmtiles` }),
    })
    expect(style.glyphs).toBe(`${ORIGIN}/basemap/fonts/{fontstack}/{range}.pbf`)
    expect(style.sprite).toBe(`${ORIGIN}/basemap/sprites/light`)
  })

  it('given an origin, when the style is built, then every URL in it starts with this origin', () => {
    const urls = resourceUrls(baseMapStyle(ORIGIN, 'en'))

    expect(urls.length).toBeGreaterThanOrEqual(3)
    expect(urls.filter((url) => !url.startsWith(`${ORIGIN}/`))).toEqual([])
  })

  it('given the flavour light, when the style is built, then it draws its background and land colours', () => {
    const { layers } = baseMapStyle(ORIGIN, 'en')
    const light = namedFlavor('light')

    expect(layers).toContainEqual(
      expect.objectContaining({ type: 'background', paint: { 'background-color': light.background } }),
    )
    expect(layers).toContainEqual(
      expect.objectContaining({ 'source-layer': 'earth', paint: { 'fill-color': light.earth } }),
    )
  })

  it('given the style, when its layers are read, then none uses landcover data (CC BY 4.0, ADR-0006)', () => {
    const sourceLayers = baseMapStyle(ORIGIN, 'en').layers.map((layer) =>
      'source-layer' in layer ? layer['source-layer'] : undefined,
    )

    expect(sourceLayers).toContain('water')
    expect(sourceLayers).not.toContain('landcover')
  })

  it('given the style, when its layers are read, then none shows points of interest such as shops', () => {
    const sourceLayers = baseMapStyle(ORIGIN, 'en').layers.map((layer) =>
      'source-layer' in layer ? layer['source-layer'] : undefined,
    )

    expect(sourceLayers).not.toContain('pois')
  })

  it('given the style, when its layers are read, then every layer except the background uses an existing source', () => {
    const { layers, sources } = baseMapStyle(ORIGIN, 'en')
    const dataLayers = layers.filter((layer) => layer.type !== 'background')

    expect(dataLayers).not.toHaveLength(0)
    for (const layer of dataLayers) {
      expect(sources, layer.id).toHaveProperty('source' in layer ? String(layer.source) : 'no source')
    }
  })

  it('given German, when the style is built, then labels prefer German names', () => {
    const labels = JSON.stringify(layoutValues(baseMapStyle(ORIGIN, 'de'), 'text-field'))

    expect(labels).toContain('"name:de"')
  })

  it('given English, when the style is built, then labels prefer English names and never use German ones', () => {
    const labels = JSON.stringify(layoutValues(baseMapStyle(ORIGIN, 'en'), 'text-field'))

    expect(labels).toContain('"name:en"')
    expect(labels).not.toContain('"name:de"')
  })

  it.each(SUPPORTED_LANGUAGES)(
    'given language %s, when the fonts of the style are read, then each has all committed glyph ranges',
    (language) => {
      const fonts = new Set(layoutValues(baseMapStyle(ORIGIN, language), 'text-font').flatMap(fontStacks))
      const expected = [...fonts].flatMap((font) =>
        GLYPH_RANGES.map((range) => `/public/basemap/fonts/${font}/${range}.pbf`),
      )

      expect([...fonts].sort()).toEqual(['Noto Sans Italic', 'Noto Sans Medium', 'Noto Sans Regular'])
      expect(expected.filter((path) => !committedGlyphs.includes(path))).toEqual([])
    },
  )
})
