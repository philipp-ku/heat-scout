import { validateStyleMin } from '@maplibre/maplibre-gl-style-spec'
import { describe, expect, it } from 'vitest'
import { i18n } from '../i18n/i18n.ts'
import type { Language } from '../i18n/languages.ts'
import {
  areaFills,
  areaTexts,
  type AreaProperties,
  berlinTileArea,
  hamburgTileArea,
  HATCHED,
  isOutlined,
  solid,
} from '../test/heatSupplyMap.ts'
import type { BaseYear, City } from './heatPlans.ts'
import { HEAT_SUPPLY_SOURCE_ID, heatSupplyLayers, heatSupplySource } from './heatSupplyLayers.ts'

const ORIGIN = 'https://myheatplan.example'
const BERLIN_YEARS = [2025, 2030, 2035, 2040, 2045] as const

const EXISTING = solid('#a50f3c', 0.75)
const PLANNED = solid('#ef6c1a', 0.75)
const POSSIBLE = solid('#f4c20d', 0.75)
const DECENTRALISED = solid('#5b4bb5', 0.75)

function layersOf(city: City, year: BaseYear, language: Language = 'en') {
  return heatSupplyLayers(city, year, i18n.getFixedT(language))
}

function textsOn(area: AreaProperties, { year = 2040, language = 'en', zoom = 15 } = {}): string[] {
  return areaTexts(layersOf('BERLIN', year as BaseYear, language as Language), area, zoom).map(({ text }) => text)
}

describe('heatSupplySource', () => {
  it('given an origin, when the source is built, then it reads the TileJSON of this origin', () => {
    expect(heatSupplySource(ORIGIN)).toMatchObject({
      type: 'vector',
      url: `${ORIGIN}/api/v1/heat-supply-tiles/tilejson.json`,
    })
  })
})

describe('heatSupplyLayers', () => {
  it.each<{ city: City; year: BaseYear }>([
    ...BERLIN_YEARS.map((year) => ({ city: 'BERLIN' as const, year })),
    { city: 'HAMBURG', year: 2040 },
  ])('given $city and $year, when the layers are built, then they are a valid MapLibre style of the heat tiles', ({ city, year }) => {
    const layers = layersOf(city, year)

    expect(layers).not.toHaveLength(0)
    for (const layer of layers) {
      // The label layer has one point per area, so an area across tile edges has its text only once.
      const sourceLayer = layer.type === 'symbol' ? 'heat_supply_area_labels' : 'heat_supply_areas'
      expect(layer).toMatchObject({ source: HEAT_SUPPLY_SOURCE_ID, 'source-layer': sourceLayer })
    }
    const errors = validateStyleMin({
      version: 8,
      glyphs: `${ORIGIN}/basemap/fonts/{fontstack}/{range}.pbf`,
      sources: { [HEAT_SUPPLY_SOURCE_ID]: heatSupplySource(ORIGIN) },
      layers,
    })
    expect(errors).toEqual([])
  })

  describe('area fill', () => {
    it.each([
      { year: 2025, fill: HATCHED },
      { year: 2030, fill: POSSIBLE },
      { year: 2035, fill: DECENTRALISED },
      { year: 2040, fill: PLANNED },
      { year: 2045, fill: EXISTING },
    ] as const)('given a Berlin area, when $year is selected, then it has the style of its category in that year', ({ year, fill }) => {
      expect(areaFills(layersOf('BERLIN', year), berlinTileArea)).toEqual([fill])
    })

    it.each([9, 12, 14, 18])('given zoom level %i, when an area is shown, then its fill is the same', (zoom) => {
      expect(areaFills(layersOf('BERLIN', 2045), berlinTileArea, zoom)).toEqual([EXISTING])
    })

    it('given no relevant heat demand, when the area is shown, then it is neither hatched nor in another category colour', () => {
      const fills = areaFills(layersOf('BERLIN', 2040), { city: 'BERLIN', category_2040: 'NO_RELEVANT_HEAT_DEMAND' })

      expect(fills).toHaveLength(1)
      expect([HATCHED, EXISTING, PLANNED, POSSIBLE, DECENTRALISED]).not.toContainEqual(fills[0])
    })

    it.each(['NO_INFORMATION', 'UNKNOWN', 'A_FUTURE_CATEGORY'])(
      'given the category %s, when the area is shown, then it is hatched',
      (category) => {
        expect(areaFills(layersOf('BERLIN', 2040), { city: 'BERLIN', category_2040: category })).toEqual([HATCHED])
      },
    )

    it('given a Hamburg area, when the Hamburg plan is selected, then it has the style of its category', () => {
      expect(areaFills(layersOf('HAMBURG', 2040), hamburgTileArea)).toEqual([PLANNED])
    })

    it.each<{ city: City; properties: AreaProperties }>([
      { city: 'HAMBURG', properties: { category_2040: 'NO_INFORMATION' } },
      { city: 'HAMBURG', properties: {} },
      { city: 'BERLIN', properties: {} },
    ])('given an area of $city with $properties, when its plan is selected, then it is hatched', ({ city, properties }) => {
      expect(areaFills(layersOf(city, 2040), { city, ...properties })).toEqual([HATCHED])
    })
  })

  describe('areas of the other city', () => {
    it.each(BERLIN_YEARS)('given the Berlin plan and %i, when a Hamburg area is in view, then nothing of it is drawn', (year) => {
      const layers = layersOf('BERLIN', year)

      expect(areaFills(layers, hamburgTileArea)).toEqual([])
      expect(areaTexts(layers, hamburgTileArea)).toEqual([])
      expect(isOutlined(layers, hamburgTileArea)).toBe(false)
      expect(isOutlined(layers, berlinTileArea)).toBe(true)
    })

    it('given the Hamburg plan, when a Berlin area is in view, then nothing of it is drawn', () => {
      const layers = layersOf('HAMBURG', 2040)

      expect(areaFills(layers, berlinTileArea)).toEqual([])
      expect(areaTexts(layers, berlinTileArea)).toEqual([])
      expect(isOutlined(layers, berlinTileArea)).toBe(false)
      expect(isOutlined(layers, hamburgTileArea)).toBe(true)
    })

    it('given the Hamburg plan, when a planned Hamburg area is in view, then it shows its expected period', () => {
      expect(areaTexts(layersOf('HAMBURG', 2040), hamburgTileArea).map(({ text }) => text)).toEqual(['until 2030'])
    })
  })

  describe('expected period', () => {
    const planned = { city: 'BERLIN', category_2040: 'HEAT_NETWORK_PLANNED' }

    it.each<{ language: Language; period: AreaProperties; text: string }>([
      { language: 'en', period: { expected_until_2040: 2030 }, text: 'until 2030' },
      { language: 'en', period: { expected_from_2040: 2030 }, text: 'from 2030' },
      { language: 'en', period: { expected_from_2040: 2030, expected_until_2040: 2035 }, text: '2030–2035' },
      { language: 'de', period: { expected_until_2040: 2030 }, text: 'bis 2030' },
      { language: 'de', period: { expected_from_2040: 2030 }, text: 'ab 2030' },
      { language: 'de', period: { expected_from_2040: 2030, expected_until_2040: 2035 }, text: '2030–2035' },
    ])('given $period in "$language", when a planned area is shown, then its text is "$text"', ({ language, period, text }) => {
      expect(textsOn({ ...planned, ...period }, { language })).toEqual([text])
    })

    it('given a planned area without a period, when it is shown, then it has no text', () => {
      expect(textsOn(planned)).toEqual([])
      // The same area with a period has one, so the missing text is no accident.
      expect(textsOn({ ...planned, expected_from_2040: 2030 })).toHaveLength(1)
    })

    it('given periods that differ per year, when a year is selected, then only the period of this year is shown', () => {
      const area = {
        city: 'BERLIN',
        category_2035: 'HEAT_NETWORK_PLANNED',
        expected_until_2035: 2035,
        category_2040: 'HEAT_NETWORK_PLANNED',
        expected_from_2040: 2036,
        category_2045: 'HEAT_NETWORK_PLANNED',
      }

      expect(textsOn(area, { year: 2035 })).toEqual(['until 2035'])
      expect(textsOn(area, { year: 2040 })).toEqual(['from 2036'])
      expect(textsOn(area, { year: 2045 })).toEqual([])
    })

    it.each(['HEAT_NETWORK_EXISTING', 'HEAT_NETWORK_POSSIBLE', 'DECENTRALISED', 'NO_RELEVANT_HEAT_DEMAND', 'NO_INFORMATION', 'UNKNOWN'])(
      'given the category %s with a period, when the area is shown, then it has no text',
      (category) => {
        const period = { expected_from_2040: 2030, expected_until_2040: 2035 }

        expect(textsOn({ ...planned, category_2040: category, ...period })).toEqual([])
        expect(textsOn({ ...planned, ...period })).toHaveLength(1)
      },
    )

    it('given a planned area, when the map is zoomed in, then the text appears at zoom level 14', () => {
      expect(textsOn(berlinTileArea, { zoom: 13.9 })).toEqual([])
      expect(textsOn(berlinTileArea, { zoom: 14 })).toEqual(['2035–2040'])
    })

    it('given the text, when its font is read, then it is one font that we host', () => {
      const [text] = areaTexts(layersOf('BERLIN', 2040), berlinTileArea)

      expect(['Noto Sans Medium', 'Noto Sans Regular']).toContain(text?.fonts)
    })
  })
})
