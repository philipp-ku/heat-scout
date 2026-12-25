import { layers, namedFlavor } from '@protomaps/basemaps'
import type { LayerSpecification, LineLayerSpecification, StyleSpecification, VectorSourceSpecification } from 'maplibre-gl'
import type { Language } from '../i18n/languages.ts'

export const BUILDING_OUTLINES_LAYER_ID = 'building-outlines'

const SOURCE_ID = 'protomaps'
const FLAVOR = 'light'

// landcover: CC BY 4.0, so it would need a credit of its own (ADR-0006).
// pois: shops and restaurants would distract from the heat supply areas.
const HIDDEN_SOURCE_LAYERS = ['landcover', 'pois']

// The base map draws buildings too pale to be seen below the heat supply areas.
const BUILDING_OUTLINES: LineLayerSpecification = {
  id: BUILDING_OUTLINES_LAYER_ID,
  type: 'line',
  source: SOURCE_ID,
  'source-layer': 'buildings',
  // At lower zoom levels the tiles contain merged blocks instead of single buildings.
  minzoom: 15,
  // Features of the kind building_part would draw lines inside a house.
  filter: ['==', ['get', 'kind'], 'building'],
  paint: {
    'line-color': '#000',
    'line-opacity': 0.55,
    'line-width': ['interpolate', ['linear'], ['zoom'], 15, 0.6, 18, 1.5],
  },
}

interface BaseMapStyle extends StyleSpecification {
  sources: { [SOURCE_ID]: VectorSourceSpecification }
}

/** Style of the self-hosted base map (ADR-0006): all files are loaded from `<origin>/basemap/`. */
export function baseMapStyle(origin: string, language: Language): BaseMapStyle {
  const baseUrl = `${origin}/basemap`
  return {
    version: 8,
    sources: { [SOURCE_ID]: { type: 'vector', url: `pmtiles://${baseUrl}/tiles.pmtiles` } },
    glyphs: `${baseUrl}/fonts/{fontstack}/{range}.pbf`,
    sprite: `${baseUrl}/sprites/${FLAVOR}`,
    layers: withBuildingOutlines(layers(SOURCE_ID, namedFlavor(FLAVOR), { lang: language }).filter(isDisplayed)),
  }
}

/** Adds the outlines directly below the first label. */
function withBuildingOutlines(baseLayers: LayerSpecification[]): LayerSpecification[] {
  const firstLabel = baseLayers.findIndex(({ type }) => type === 'symbol')
  return baseLayers.toSpliced(firstLabel, 0, BUILDING_OUTLINES)
}

function isDisplayed(layer: LayerSpecification): boolean {
  return !('source-layer' in layer && HIDDEN_SOURCE_LAYERS.includes(String(layer['source-layer'])))
}
