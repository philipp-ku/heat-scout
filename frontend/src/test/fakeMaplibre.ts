// Test double for 'maplibre-gl': jsdom has no WebGL, so the real map cannot be created in tests.
// Use it with `vi.mock('maplibre-gl', () => import('../test/fakeMaplibre'))` and inspect
// `fakeMaps` to see which maps were created and removed.
//
// The fake map keeps the state that a user would see (sources, ordered layers, images, markers and
// camera movements), so tests check the result and not which MapLibre method led to it. Like the
// real map, it rejects changes of the style before the style has loaded and after its removal.
import type {
  CameraOptions,
  LayerSpecification,
  LngLatLike,
  SourceSpecification,
  StyleSpecification,
} from 'maplibre-gl'
import { vi } from 'vitest'

export interface FakeMapOptions {
  container: HTMLElement | string
  style?: StyleSpecification | string
  [option: string]: unknown
}

export interface CameraMove {
  readonly method: string
  readonly options: CameraOptions & { readonly essential?: boolean; readonly padding?: unknown }
}

/** A source as the map returns it; a new URL makes the map load the source again. */
type FakeSource = SourceSpecification & { readonly setUrl: (url: string) => void }

export interface TileRefresh {
  readonly sourceId: string
  readonly tiles: readonly { readonly x: number; readonly y: number; readonly z: number }[]
}

export interface SourceReload {
  readonly sourceId: string
  readonly url: string
}

type Listener = (event: { type: string; [property: string]: unknown }) => unknown
type LayerGroup = 'paint' | 'layout'

/** What the map shows after all movements have ended. */
export interface FakeCamera {
  readonly center?: readonly [longitude: number, latitude: number]
  readonly zoom: number
  readonly padding?: unknown
}

// The real map starts at this zoom level if its options have none.
const DEFAULT_ZOOM = 0

const EMPTY_STYLE: StyleSpecification = { version: 8, sources: {}, layers: [] }

export class FakeMap {
  readonly options: FakeMapOptions
  readonly images = new globalThis.Map<string, unknown>()
  readonly markers: FakeMarker[] = []
  /** Movements before the style has loaded: they belong to the start view. */
  readonly startMoves: CameraMove[] = []
  /** Movements since the style has loaded. */
  readonly cameraMoves: CameraMove[] = []
  readonly sourceReloads: SourceReload[] = []
  readonly tileRefreshes: TileRefresh[] = []
  readonly remove = vi.fn(() => {
    this.isRemoved = true
    this.listeners.clear()
  })
  readonly addControl = vi.fn().mockReturnThis()
  readonly resize = vi.fn().mockReturnThis()

  private readonly listeners = new globalThis.Map<string, Set<Listener>>()
  private style: StyleSpecification
  private isLoaded = false
  private isRemoved = false
  private view: FakeCamera

  constructor(options: FakeMapOptions) {
    this.options = options
    this.style = structuredClone(typeof options.style === 'object' ? options.style : EMPTY_STYLE)
    // Like the real map, the options have no padding of the camera; it needs a movement.
    const { center, zoom } = options as CameraOptions
    this.view = { center: center && lngLat(center), zoom: zoom ?? DEFAULT_ZOOM }
    fakeMaps.push(this)
  }

  // --- For tests ---

  /** Finishes loading the style, with the events of the real map in their real order. */
  finishLoading(): void {
    this.isLoaded = true
    this.fire('styledata')
    this.fire('style.load')
    this.fire('load')
  }

  fire(type: string, properties: Record<string, unknown> = {}): void {
    for (const listener of [...(this.listeners.get(type) ?? [])]) {
      listener({ type, target: this, ...properties })
    }
  }

  /** Passes a zoom level in the middle of a flight, with the events of the real map. */
  flyThroughZoom(zoom: number): void {
    this.view = { ...this.view, zoom }
    this.fire('zoom')
  }

  /** Changes the zoom level like a user, with the events of the real map. */
  zoomTo(zoom: number): void {
    this.changeZoom(zoom)
  }

  /** Ends a movement of the map by the user, with the events of the real map. */
  endMove(): void {
    this.fire('movestart')
    this.fire('move')
    this.fire('moveend')
  }

  get camera(): FakeCamera {
    return this.view
  }

  get layers(): readonly LayerSpecification[] {
    return this.style.layers
  }

  get sources(): Readonly<Record<string, SourceSpecification>> {
    return this.style.sources
  }

  // --- Events ---

  on(type: string, listener: Listener): { unsubscribe: () => void } {
    const listeners = this.listeners.get(type) ?? new Set<Listener>()
    this.listeners.set(type, listeners.add(listener))
    return { unsubscribe: () => this.off(type, listener) }
  }

  off(type: string, listener: Listener): this {
    this.listeners.get(type)?.delete(listener)
    return this
  }

  once(type: string, listener?: Listener): this | Promise<unknown> {
    if (listener === undefined) {
      return new Promise((resolve) => void this.once(type, resolve))
    }
    const subscription = this.on(type, (event) => {
      subscription.unsubscribe()
      return listener(event)
    })
    return this
  }

  // --- Style ---

  isStyleLoaded(): boolean {
    return this.isLoaded
  }

  loaded(): boolean {
    return this.isLoaded
  }

  getStyle(): StyleSpecification {
    return structuredClone(this.style)
  }

  setStyle(style: StyleSpecification): this {
    this.assertUsable()
    this.style = structuredClone(style)
    return this
  }

  getSource(id: string): FakeSource | undefined {
    const source = this.style.sources[id]
    return source && { ...source, setUrl: (url) => this.reloadSource(id, url) }
  }

  // The real map reloads failed tiles only if they are named; without names they hang (6.22).
  refreshTiles(sourceId: string, tiles: TileRefresh['tiles']): void {
    this.assertUsable()
    this.tileRefreshes.push({ sourceId, tiles: tiles.map(({ x, y, z }) => ({ x, y, z })) })
  }

  addSource(id: string, source: SourceSpecification): this {
    this.assertStyleLoaded()
    if (this.getSource(id)) {
      throw new Error(`Source "${id}" already exists.`)
    }
    this.style.sources[id] = structuredClone(source)
    return this
  }

  removeSource(id: string): this {
    this.assertStyleLoaded()
    delete this.style.sources[id]
    return this
  }

  getLayer(id: string): LayerSpecification | undefined {
    return this.layers.find((layer) => layer.id === id)
  }

  getLayersOrder(): string[] {
    return this.layers.map((layer) => layer.id)
  }

  addLayer(layer: LayerSpecification, beforeId?: string): this {
    this.assertStyleLoaded()
    if (this.getLayer(layer.id)) {
      throw new Error(`Layer "${layer.id}" already exists on this map.`)
    }
    if ('source' in layer && !this.getSource(layer.source)) {
      throw new Error(`Source "${layer.source}" of layer "${layer.id}" does not exist.`)
    }
    const index = beforeId === undefined ? this.layers.length : this.indexOf(beforeId)
    this.style.layers.splice(index, 0, structuredClone(layer))
    return this
  }

  removeLayer(id: string): this {
    this.assertStyleLoaded()
    this.style.layers.splice(this.indexOf(id), 1)
    return this
  }

  moveLayer(id: string, beforeId?: string): this {
    const layer = this.existingLayer(id)
    return this.removeLayer(id).addLayer(layer, beforeId)
  }

  setFilter(id: string, filter?: unknown): this {
    this.assertStyleLoaded()
    Object.assign(this.existingLayer(id), { filter: structuredClone(filter) ?? undefined })
    return this
  }

  setPaintProperty(id: string, name: string, value: unknown): this {
    return this.setProperty('paint', id, name, value)
  }

  setLayoutProperty(id: string, name: string, value: unknown): this {
    return this.setProperty('layout', id, name, value)
  }

  hasImage(id: string): boolean {
    return this.images.has(id)
  }

  addImage(id: string, image: unknown): this {
    this.assertUsable()
    if (this.hasImage(id)) {
      throw new Error(`An image named "${id}" already exists.`)
    }
    this.images.set(id, image)
    return this
  }

  // --- Camera ---

  getZoom(): number {
    return this.view.zoom
  }

  flyTo(options: CameraMove['options']): this {
    return this.recordMove('flyTo', options)
  }

  easeTo(options: CameraMove['options']): this {
    return this.recordMove('easeTo', options)
  }

  jumpTo(options: CameraMove['options']): this {
    return this.recordMove('jumpTo', options)
  }

  panTo(center: LngLatLike): this {
    return this.recordMove('panTo', { center })
  }

  setCenter(center: LngLatLike): this {
    return this.recordMove('setCenter', { center })
  }

  setZoom(zoom: number): this {
    return this.recordMove('setZoom', { zoom })
  }

  setPadding(padding: unknown): this {
    return this.recordMove('setPadding', { padding })
  }

  fitBounds(bounds: unknown): this {
    return this.recordMove('fitBounds', { bounds } as CameraMove['options'])
  }

  private reloadSource(sourceId: string, url: string): void {
    this.assertUsable()
    Object.assign(this.style.sources[sourceId], { url })
    this.sourceReloads.push({ sourceId, url })
  }

  private recordMove(method: string, options: CameraMove['options']): this {
    this.assertUsable()
    const moves = this.isLoaded ? this.cameraMoves : this.startMoves
    moves.push({ method, options })
    this.arriveAt(options)
    return this
  }

  /** Every movement arrives at once, with the events of the real map. */
  private arriveAt({ center, zoom, padding }: CameraMove['options']): void {
    this.fire('movestart')
    this.view = {
      center: center ? lngLat(center) : this.view.center,
      zoom: this.view.zoom,
      padding: padding ?? this.view.padding,
    }
    this.fire('move')
    if (zoom !== undefined && zoom !== this.view.zoom) {
      this.changeZoom(zoom)
    }
    this.fire('moveend')
  }

  private changeZoom(zoom: number): void {
    this.fire('zoomstart')
    this.view = { ...this.view, zoom }
    this.fire('zoom')
    this.fire('zoomend')
  }

  private setProperty(group: LayerGroup, id: string, name: string, value: unknown): this {
    this.assertStyleLoaded()
    const layer = this.existingLayer(id) as Partial<Record<LayerGroup, Record<string, unknown>>>
    layer[group] = { ...layer[group], [name]: structuredClone(value) ?? undefined }
    return this
  }

  private indexOf(layerId: string): number {
    return this.layers.indexOf(this.existingLayer(layerId))
  }

  private existingLayer(id: string): LayerSpecification {
    const layer = this.getLayer(id)
    if (!layer) {
      throw new Error(`The layer "${id}" does not exist in the map's style.`)
    }
    return layer
  }

  private assertStyleLoaded(): void {
    this.assertUsable()
    if (!this.isLoaded) {
      throw new Error('Style is not done loading.')
    }
  }

  private assertUsable(): void {
    if (this.isRemoved) {
      throw new Error('The map was removed.')
    }
  }
}

interface FakeMarkerOptions {
  readonly element?: HTMLElement
}

export class FakeMarker {
  private readonly element: HTMLElement
  private readonly hasDefaultElement: boolean
  private position?: LngLatLike
  private map?: FakeMap

  constructor(options: FakeMarkerOptions = {}) {
    this.hasDefaultElement = options.element === undefined
    this.element = options.element ?? document.createElement('div')
  }

  setLngLat(position: LngLatLike): this {
    this.position = position
    return this
  }

  /** The position as [longitude, latitude], in whichever form it was set. */
  get coordinates(): readonly [number, number] | undefined {
    return this.position && lngLat(this.position)
  }

  addTo(map: FakeMap): this {
    if (!this.position) {
      throw new Error('A marker needs a position before it is added to a map.')
    }
    this.remove()
    this.map = map
    map.markers.push(this)
    if (this.hasDefaultElement && !this.element.hasAttribute('aria-label')) {
      this.element.setAttribute('aria-label', 'Map marker')
    }
    this.element.setAttribute('role', this.element.getAttribute('role') ?? 'img')
    const { container } = map.options
    if (typeof container !== 'string') {
      container.append(this.element)
    }
    return this
  }

  remove(): this {
    this.map?.markers.splice(this.map.markers.indexOf(this), 1)
    this.map = undefined
    this.element.remove()
    return this
  }

  getElement(): HTMLElement {
    return this.element
  }
}

/** A position in any form that MapLibre accepts as [longitude, latitude]. */
export function lngLat(position: LngLatLike): readonly [number, number] {
  if (Array.isArray(position)) {
    return [position[0], position[1]]
  }
  return ['lng' in position ? position.lng : position.lon, position.lat]
}

export const fakeMaps: FakeMap[] = []

export function resetFakeMaps(): void {
  fakeMaps.length = 0
}

// maplibre-gl 6 has named exports only (no default export), so the fake mirrors that.
export const Map = FakeMap
export const Marker = FakeMarker

// Global setup functions of maplibre-gl, called by map/mapLibreSetup.ts.
export const setWorkerUrl = vi.fn()
export const addProtocol = vi.fn()
