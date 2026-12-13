import { Map, type StyleSpecification } from 'maplibre-gl'
import 'maplibre-gl/dist/maplibre-gl.css'
import { useEffect, useRef } from 'react'
import './MapView.css'

// Empty style until the self-hosted base map is added (ADR-0006).
const EMPTY_STYLE: StyleSpecification = { version: 8, sources: {}, layers: [] }

export function MapView() {
  const containerRef = useRef<HTMLDivElement>(null)

  useEffect(() => {
    const container = containerRef.current
    if (!container) {
      return
    }
    const map = new Map({ container, style: EMPTY_STYLE })
    return () => map.remove()
  }, [])

  return <div ref={containerRef} className="map-view" data-testid="map" />
}
