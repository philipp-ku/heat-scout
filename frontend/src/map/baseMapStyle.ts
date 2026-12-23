import { layers, namedFlavor } from '@protomaps/basemaps'
import type { LayerSpecification, StyleSpecification, VectorSourceSpecification } from 'maplibre-gl'
import type { Language } from '../i18n/languages.ts'

const FLAVOR = 'light'

// landcover: CC BY 4.0, so it would need a credit of its own (ADR-0006).
// pois: shops and restaurants would distract from the heat supply areas.
const HIDDEN_SOURCE_LAYERS = ['landcover', 'pois']

interface BaseMapStyle extends StyleSpecification {
  sources: { protomaps: VectorSourceSpecification }
}

/** Style of the self-hosted base map (ADR-0006): all files are loaded from `<origin>/basemap/`. */
export function baseMapStyle(origin: string, language: Language): BaseMapStyle {
  const baseUrl = `${origin}/basemap`
  return {
    version: 8,
    sources: { protomaps: { type: 'vector', url: `pmtiles://${baseUrl}/tiles.pmtiles` } },
    glyphs: `${baseUrl}/fonts/{fontstack}/{range}.pbf`,
    sprite: `${baseUrl}/sprites/${FLAVOR}`,
    layers: layers('protomaps', namedFlavor(FLAVOR), { lang: language }).filter(isDisplayed),
  }
}

function isDisplayed(layer: LayerSpecification): boolean {
  return !('source-layer' in layer && HIDDEN_SOURCE_LAYERS.includes(String(layer['source-layer'])))
}
