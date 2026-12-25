// Test double for 'maplibre-gl': jsdom has no WebGL, so the real map cannot be created in tests.
// Use it with `vi.mock('maplibre-gl', () => import('../test/fakeMaplibre'))` and inspect
// `fakeMaps` to see which maps were created and removed.
//
// The fake map keeps the state that a user would see (sources, ordered layers, images, markers,
// credits and camera movements), so tests check the result and not which MapLibre method led to it. Like the
// real map, it rejects changes of the style before the style has loaded and after its removal.
//
// Clicks are DOM events on the canvas, which the map turns into its own events like the real one: a
// click on a marker therefore reaches the map as well, unless the marker stops it.
import type {
  AttributionControlOptions,
  CameraOptions,
  LayerSpecification,
  LngLatLike,
  PaddingOptions,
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

/** What the map needs of a control. */
interface FakeControl {
  onAdd(map: FakeMap): void
  onRemove(map: FakeMap): void
}

/** What the map shows after all movements have ended. */
export interface FakeCamera {
  readonly center?: readonly [longitude: number, latitude: number]
  readonly zoom: number
  readonly padding?: unknown
}

/** Pixels from the top left corner of the map. */
export interface FakePoint {
  readonly x: number
  readonly y: number
}

// Mouse events of the DOM that the real map fires again as its own events.
const MOUSE_EVENTS = ['mousedown', 'mouseup', 'click', 'dblclick'] as const
/** The size of the world at zoom level 0. */
const WORLD_SIZE_PX = 512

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
    this.controls.splice(0).forEach((control) => control.onRemove(this))
    this.isRemoved = true
    this.listeners.clear()
    this.canvasContainer.remove()
    this.container?.classList.remove('maplibregl-map')
  })
  readonly resize = vi.fn().mockReturnThis()

  private readonly controls: FakeControl[] = []
  private readonly container?: HTMLElement
  private readonly canvasContainer = document.createElement('div')
  private readonly canvas = document.createElement('canvas')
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
    this.container = typeof options.container === 'string' ? undefined : options.container
    this.setUpContainer()
    this.addDefaultAttributionControl()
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

  /** Shows another part of the map like a user, with the events of the real map. */
  goTo(center: LngLatLike, zoom: number): void {
    this.moveLikeUser({ ...this.view, center: lngLat(center), zoom })
  }

  /** Clicks or taps on a point, with all events of the real map. */
  click(point: FakePoint): void {
    for (const type of ['mousedown', 'mouseup', 'click'] as const) {
      this.dispatch(type, point)
    }
  }

  /** Double-clicks on a point: both single clicks come first, then the map zooms in. */
  doubleClick(point: FakePoint): void {
    this.click(point)
    this.finishDoubleClick(point)
  }

  /** The second half of a double click, for the pause between both clicks. */
  finishDoubleClick(point: FakePoint): void {
    this.click(point)
    this.dispatch('dblclick', point)
    this.zoomInAround(point)
  }

  /**
   * Double-taps on a point. The real map zooms at the end of the second touch and prevents the mouse
   * events that would follow (TapZoomHandler), so there is neither a second click nor a dblclick.
   */
  doubleTap(point: FakePoint): void {
    const lngLat = this.unproject(point)
    this.fire('touchstart', { point, lngLat })
    this.fire('touchend', { point, lngLat })
    this.click(point)
    this.fire('touchstart', { point, lngLat })
    this.fire('touchend', { point, lngLat })
    this.zoomInAround(point)
  }

  /** Drags the map. The real map does not report the click that the browser sends at the end. */
  drag(from: FakePoint, to: FakePoint): void {
    this.dispatch('mousedown', from)
    this.fire('dragstart')
    this.moveLikeUser(this.viewWith(this.unproject(from), to, this.view.zoom))
    this.fire('dragend')
    this.dispatch('mouseup', to)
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

  /** The controls with credits that the map shows at the moment. */
  get attributionControls(): readonly FakeAttributionControl[] {
    return this.controls.filter((control) => control instanceof FakeAttributionControl)
  }

  /** The credits in all controls, as HTML; two controls with the same credit show it twice. */
  get credits(): readonly string[] {
    return this.attributionControls.flatMap((control) => control.credits)
  }

  // --- Controls ---

  addControl(control: FakeControl): this {
    this.assertUsable()
    control.onAdd(this)
    this.controls.push(control)
    return this
  }

  // Like in the real map, the control is told even if it is not on the map (any more).
  removeControl(control: FakeControl): this {
    if (this.hasControl(control)) {
      this.controls.splice(this.controls.indexOf(control), 1)
    }
    control.onRemove(this)
    return this
  }

  hasControl(control: FakeControl): boolean {
    return this.controls.includes(control)
  }

  // --- Container and positions ---

  getContainer(): HTMLElement | undefined {
    return this.container
  }

  getCanvasContainer(): HTMLElement {
    return this.canvasContainer
  }

  getCanvas(): HTMLCanvasElement {
    return this.canvas
  }

  /** Like in the real map, the centre of the camera is in the middle of the part without padding. */
  project(position: LngLatLike): FakePoint {
    const middle = this.middleOfFreePart()
    const center = worldPixels(this.view.center ?? [0, 0], this.view.zoom)
    const point = worldPixels(lngLat(position), this.view.zoom)
    return { x: middle.x + point.x - center.x, y: middle.y + point.y - center.y }
  }

  unproject(point: FakePoint): FakeLngLat {
    const middle = this.middleOfFreePart()
    const center = worldPixels(this.view.center ?? [0, 0], this.view.zoom)
    return fromWorldPixels({ x: center.x + point.x - middle.x, y: center.y + point.y - middle.y }, this.view.zoom)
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

  private addDefaultAttributionControl(): void {
    const options = this.options.attributionControl as false | AttributionControlOptions | undefined
    if (options !== false) {
      this.addControl(new FakeAttributionControl(options))
    }
  }

  private setUpContainer(): void {
    this.canvasContainer.className = 'maplibregl-canvas-container maplibregl-interactive'
    this.canvas.className = 'maplibregl-canvas'
    this.canvasContainer.append(this.canvas)
    this.container?.classList.add('maplibregl-map')
    this.container?.append(this.canvasContainer)
    for (const type of MOUSE_EVENTS) {
      this.canvasContainer.addEventListener(type, (originalEvent) => {
        // The map fills the page, so the position in the page is also the one in the map.
        const point = { x: originalEvent.clientX, y: originalEvent.clientY }
        this.fire(type, { point, lngLat: this.unproject(point), originalEvent })
      })
    }
  }

  private dispatch(type: (typeof MOUSE_EVENTS)[number], { x, y }: FakePoint): void {
    this.canvas.dispatchEvent(new MouseEvent(type, { bubbles: true, cancelable: true, clientX: x, clientY: y }))
  }

  private zoomInAround(point: FakePoint): void {
    this.moveLikeUser(this.viewWith(this.unproject(point), point, this.view.zoom + 1))
  }

  /** The view at a zoom level that shows a position at a point. */
  private viewWith(position: FakeLngLat, point: FakePoint, zoom: number): FakeCamera {
    const middle = this.middleOfFreePart()
    const { x, y } = worldPixels(lngLat(position), zoom)
    const center = fromWorldPixels({ x: x + middle.x - point.x, y: y + middle.y - point.y }, zoom)
    return { ...this.view, center: center.toArray(), zoom }
  }

  private moveLikeUser(view: FakeCamera): void {
    this.fire('movestart')
    this.view = { ...view, zoom: this.view.zoom }
    this.fire('move')
    if (view.zoom !== this.view.zoom) {
      this.changeZoom(view.zoom)
    }
    this.fire('moveend')
  }

  private middleOfFreePart(): FakePoint {
    // jsdom has no layout; the map fills the page.
    const width = this.container?.clientWidth || window.innerWidth
    const height = this.container?.clientHeight || window.innerHeight
    const { top = 0, right = 0, bottom = 0, left = 0 } = (this.view.padding ?? {}) as Partial<PaddingOptions>
    return { x: (left + width - right) / 2, y: (top + height - bottom) / 2 }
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

/** The control that shows the credits of the map and of the sources in its style. */
export class FakeAttributionControl implements FakeControl {
  readonly options: AttributionControlOptions
  private map?: FakeMap

  constructor(options: AttributionControlOptions = { compact: true }) {
    this.options = options
  }

  onAdd(map: FakeMap): void {
    this.map = map
  }

  // The real control fails here if it is removed a second time, e.g. after the map was removed.
  onRemove(): void {
    if (!this.map) {
      throw new TypeError('The attribution control is not on a map.')
    }
    this.map = undefined
  }

  /** Own credits first; a credit that is part of another one is left out, as in the real control. */
  get credits(): readonly string[] {
    const own = [this.options.customAttribution ?? []].flat()
    const credits = [...new Set([...own, ...this.creditsOfSources()])]
    return credits.filter((credit) => !credits.some((other) => other !== credit && other.includes(credit)))
  }

  private creditsOfSources(): string[] {
    if (!this.map?.isStyleLoaded()) {
      return []
    }
    return Object.values(this.map.sources).flatMap((source) =>
      'attribution' in source && source.attribution ? [source.attribution] : [],
    )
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
    map.getCanvasContainer().append(this.element)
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

/** What the events of the map contain as position. */
class FakeLngLat {
  readonly lng: number
  readonly lat: number

  constructor(lng: number, lat: number) {
    this.lng = lng
    this.lat = lat
  }

  toArray(): [number, number] {
    return [this.lng, this.lat]
  }
}

/** The position in Web Mercator, in pixels from the northwest corner of the world. */
function worldPixels([longitude, latitude]: readonly [number, number], zoom: number): FakePoint {
  const worldSize = WORLD_SIZE_PX * 2 ** zoom
  const radians = (latitude * Math.PI) / 180
  return {
    x: ((longitude + 180) / 360) * worldSize,
    y: ((1 - Math.asinh(Math.tan(radians)) / Math.PI) / 2) * worldSize,
  }
}

function fromWorldPixels({ x, y }: FakePoint, zoom: number): FakeLngLat {
  const worldSize = WORLD_SIZE_PX * 2 ** zoom
  const latitude = Math.atan(Math.sinh(Math.PI * (1 - (2 * y) / worldSize)))
  return new FakeLngLat((x / worldSize) * 360 - 180, (latitude * 180) / Math.PI)
}

export const fakeMaps: FakeMap[] = []

export function resetFakeMaps(): void {
  fakeMaps.length = 0
}

// maplibre-gl 6 has named exports only (no default export), so the fake mirrors that.
export const Map = FakeMap
export const Marker = FakeMarker
export const AttributionControl = FakeAttributionControl

// Global setup functions of maplibre-gl, called by map/mapLibreSetup.ts.
export const setWorkerUrl = vi.fn()
export const addProtocol = vi.fn()
