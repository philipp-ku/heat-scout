import type { TFunction } from 'i18next'
import type {
  ExpressionSpecification,
  FilterSpecification,
  LayerSpecification,
  VectorSourceSpecification,
} from 'maplibre-gl'
import { CATEGORY_STYLES, type Category, type SolidStyle } from './categoryStyles.ts'
import type { BaseYear, City } from './heatPlans.ts'

export const HEAT_SUPPLY_SOURCE_ID = 'heat-supply'
/** The heat supply tiles start at this zoom level. */
export const HEAT_SUPPLY_MIN_ZOOM = 9
export const HATCH_IMAGE_ID = 'heat-supply-hatch'

const OUTLINE_MIN_ZOOM = 13
const PERIOD_MIN_ZOOM = 14

const AREAS = { source: HEAT_SUPPLY_SOURCE_ID, 'source-layer': 'heat_supply_areas' } as const
// One point per area with a planned heat network, so that areas across tile edges get their text once.
const AREA_LABELS = { source: HEAT_SUPPLY_SOURCE_ID, 'source-layer': 'heat_supply_area_labels' } as const

const PLANNED: Category = 'HEAT_NETWORK_PLANNED'

const SOLID_STYLES = Object.entries(CATEGORY_STYLES).filter(
  (entry): entry is [string, SolidStyle] => entry[1].kind === 'solid',
)

/** The vector tiles of our API; it names the tile URLs in a TileJSON document (ADR-0006). */
export function heatSupplySource(origin: string): VectorSourceSpecification {
  return { type: 'vector', url: `${origin}/api/v1/heat-supply-tiles/tilejson.json` }
}

/** The layers that show the statements of one heat plan for one year, from bottom to top. */
export function heatSupplyLayers(city: City, year: BaseYear, t: TFunction): LayerSpecification[] {
  const isInPlan: ExpressionSpecification = ['==', ['get', 'city'], city]
  const category: ExpressionSpecification = ['get', `category_${year}`]
  const isSolid: ExpressionSpecification = ['in', category, ['literal', SOLID_STYLES.map(([name]) => name)]]
  return [
    solidAreas(category, ['all', isInPlan, isSolid]),
    // Also areas without a statement for the year and categories that this version does not know.
    hatchedAreas(['all', isInPlan, ['!', isSolid]]),
    outlines(isInPlan),
    expectedPeriods(year, ['all', isInPlan, ['==', category, PLANNED]], t),
  ]
}

function solidAreas(category: ExpressionSpecification, filter: FilterSpecification): LayerSpecification {
  return {
    id: 'heat-supply-solid',
    type: 'fill',
    ...AREAS,
    filter,
    paint: {
      'fill-color': matchCategory(category, ({ color }) => color, 'transparent'),
      'fill-opacity': matchCategory(category, ({ opacity }) => opacity, 0),
    },
  }
}

function matchCategory<T extends string | number>(
  category: ExpressionSpecification,
  valueOf: (style: SolidStyle) => T,
  fallback: T,
): ExpressionSpecification {
  const cases = SOLID_STYLES.flatMap(([name, style]) => [name, valueOf(style)])
  return ['match', category, ...cases, fallback] as unknown as ExpressionSpecification
}

function hatchedAreas(filter: FilterSpecification): LayerSpecification {
  return {
    id: 'heat-supply-hatched',
    type: 'fill',
    ...AREAS,
    filter,
    paint: { 'fill-pattern': HATCH_IMAGE_ID },
  }
}

function outlines(filter: FilterSpecification): LayerSpecification {
  return {
    id: 'heat-supply-outline',
    type: 'line',
    ...AREAS,
    minzoom: OUTLINE_MIN_ZOOM,
    filter,
    paint: { 'line-color': '#fff', 'line-width': 1 },
  }
}

function expectedPeriods(year: BaseYear, filter: FilterSpecification, t: TFunction): LayerSpecification {
  return {
    id: 'heat-supply-period',
    type: 'symbol',
    ...AREA_LABELS,
    minzoom: PERIOD_MIN_ZOOM,
    filter,
    layout: {
      'text-field': periodText(`expected_from_${year}`, `expected_until_${year}`, t),
      'text-font': ['Noto Sans Medium'],
      'text-size': 13,
    },
    paint: { 'text-color': '#3d1600', 'text-halo-color': '#fff', 'text-halo-width': 1.5 },
  }
}

function periodText(fromProperty: string, untilProperty: string, t: TFunction): ExpressionSpecification {
  const from = `{${fromProperty}}`
  const until = `{${untilProperty}}`
  return [
    'case',
    ['all', ['has', fromProperty], ['has', untilProperty]],
    [
      'case',
      ['==', ['get', fromProperty], ['get', untilProperty]],
      textWithProperties(from),
      textWithProperties(t('map.period.between', { from, until })),
    ],
    ['has', fromProperty],
    textWithProperties(t('map.period.from', { from })),
    ['has', untilProperty],
    textWithProperties(t('map.period.until', { until })),
    '',
  ]
}

/**
 * Replaces each {property} in a text by the value of this property of the area. Translations of
 * `map.period` must therefore keep their placeholders and contain no other curly brackets.
 */
function textWithProperties(text: string): ExpressionSpecification {
  const parts = text
    .split(/\{(\w+)\}/)
    .map((part, index) => (index % 2 === 0 ? part : ['to-string', ['get', part]]))
  return ['concat', ...parts] as ExpressionSpecification
}
