// Shows what MapLibre would draw for an area: evaluates filters and style expressions with the
// MapLibre style specification, so tests do not depend on how the layers are structured.
import {
  Color,
  type Feature,
  featureFilter,
  latest,
  normalizePropertyExpression,
  type StylePropertySpecification,
} from '@maplibre/maplibre-gl-style-spec'
import type { LayerSpecification } from 'maplibre-gl'
import { HATCH_IMAGE_ID } from '../map/heatSupplyLayers.ts'

/** Properties of an area in the heat supply tiles (#75). */
export type AreaProperties = Readonly<Record<string, string | number>>

export type AreaFill = { readonly color: string; readonly opacity: number } | { readonly pattern: string }

export interface OutlineStyle {
  readonly color: string
  readonly opacity: number
  readonly width: number
}

const POLYGON = 3
const STREET_LEVEL_ZOOM = 15

/** A Berlin area whose category and expected period are different in every year. */
export const berlinTileArea: AreaProperties = {
  city: 'BERLIN',
  category_2025: 'NO_INFORMATION',
  category_2030: 'HEAT_NETWORK_POSSIBLE',
  category_2035: 'DECENTRALISED',
  category_2040: 'HEAT_NETWORK_PLANNED',
  expected_from_2040: 2035,
  expected_until_2040: 2040,
  category_2045: 'HEAT_NETWORK_EXISTING',
}

/** A Hamburg area: the heat plan only makes a statement for 2040. */
export const hamburgTileArea: AreaProperties = {
  city: 'HAMBURG',
  category_2040: 'HEAT_NETWORK_PLANNED',
  expected_until_2040: 2030,
}

export const HATCHED: AreaFill = { pattern: HATCH_IMAGE_ID }

/** The style of a solid area, comparable with the result of areaFills. */
export function solid(color: string, opacity: number): AreaFill {
  return { color: String(Color.parse(color)), opacity }
}

/** Everything that fills the area at a zoom level; fully transparent fills are left out. */
export function areaFills(
  layers: readonly LayerSpecification[],
  area: AreaProperties,
  zoom: number = STREET_LEVEL_ZOOM,
): AreaFill[] {
  return matchingLayers(layers, 'fill', area, zoom).flatMap((layer): AreaFill[] => {
    const opacity = Number(evaluate(layer, 'paint', 'fill-opacity', area, zoom))
    const pattern = evaluate(layer, 'paint', 'fill-pattern', area, zoom)
    if (opacity === 0) {
      return []
    }
    if (pattern) {
      return [{ pattern: String(pattern) }]
    }
    const color = evaluate(layer, 'paint', 'fill-color', area, zoom) as Color
    return color.a === 0 ? [] : [{ color: String(color), opacity }]
  })
}

/** All texts on the area at a zoom level, each with its font stack. */
export function areaTexts(
  layers: readonly LayerSpecification[],
  area: AreaProperties,
  zoom: number = STREET_LEVEL_ZOOM,
): { text: string; fonts: string }[] {
  return matchingLayers(layers, 'symbol', area, zoom)
    .map((layer) => ({
      text: String(evaluate(layer, 'layout', 'text-field', area, zoom) ?? ''),
      fonts: String(evaluate(layer, 'layout', 'text-font', area, zoom)),
    }))
    .filter(({ text }) => text !== '')
}

/** Whether the area has an outline at a zoom level. */
export function isOutlined(
  layers: readonly LayerSpecification[],
  area: AreaProperties,
  zoom: number = STREET_LEVEL_ZOOM,
): boolean {
  return matchingLayers(layers, 'line', area, zoom).length > 0
}

/** The style of every visible outline of an area or building at a zoom level. */
export function outlineStyles(
  layers: readonly LayerSpecification[],
  properties: AreaProperties,
  zoom: number,
): OutlineStyle[] {
  return matchingLayers(layers, 'line', properties, zoom)
    .map((layer) => {
      const color = evaluate(layer, 'paint', 'line-color', properties, zoom) as Color
      const [red, green, blue, alpha] = color.rgb
      return {
        color: String(new Color(red, green, blue, 1)),
        // The transparency may be part of the colour or a property of its own.
        opacity: alpha * Number(evaluate(layer, 'paint', 'line-opacity', properties, zoom)),
        width: Number(evaluate(layer, 'paint', 'line-width', properties, zoom)),
      }
    })
    .filter(({ opacity, width }) => opacity > 0 && width > 0)
}

/** The lines around buildings of the base map; its labels of house numbers use the same data. */
export function isBuildingOutline(layer: LayerSpecification): boolean {
  return layer.type === 'line' && layer['source-layer'] === 'buildings'
}

function matchingLayers(
  layers: readonly LayerSpecification[],
  type: 'fill' | 'line' | 'symbol',
  area: AreaProperties,
  zoom: number,
): LayerSpecification[] {
  return layers.filter((layer) => {
    const { minzoom = 0, maxzoom = 25 } = layer
    const isShown = layer.layout?.visibility !== 'none' && minzoom <= zoom && zoom < maxzoom
    return layer.type === type && isShown && matchesFilter(layer, area, zoom)
  })
}

function matchesFilter(layer: LayerSpecification, area: AreaProperties, zoom: number): boolean {
  const filter = 'filter' in layer ? layer.filter : undefined
  return featureFilter(filter, 'filter').filter({ zoom }, feature(area))
}

function evaluate(
  layer: LayerSpecification,
  group: 'paint' | 'layout',
  property: string,
  area: AreaProperties,
  zoom: number,
): unknown {
  const values: Readonly<Record<string, unknown>> = { ...layer[group] }
  const specifications = latest[`${group}_${layer.type}` as keyof typeof latest] as Readonly<
    Record<string, StylePropertySpecification>
  >
  const specification = specifications[property]
  const value = (values[property] ?? specification.default) as Parameters<typeof normalizePropertyExpression>[0]
  if (value === undefined) {
    return undefined
  }
  const expression = normalizePropertyExpression(value, property, specification)
  return expression.evaluate({ zoom }, feature(area), {}, undefined, [HATCH_IMAGE_ID])
}

function feature(properties: AreaProperties): Feature {
  return { type: POLYGON, properties: { ...properties }, geometry: [] }
}
