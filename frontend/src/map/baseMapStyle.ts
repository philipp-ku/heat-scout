import { layers, namedFlavor } from '@protomaps/basemaps'
import type { LayerSpecification, StyleSpecification, VectorSourceSpecification } from 'maplibre-gl'
import type { Language } from '../i18n/languages.ts'

// Pale and without points of interest, so that the heat supply areas stand out.
const FLAVOR = 'white'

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

/** The landcover data is CC BY 4.0 and not displayed, so it needs no credit (ADR-0006). */
function isDisplayed(layer: LayerSpecification): boolean {
  return !('source-layer' in layer && layer['source-layer'] === 'landcover')
}
