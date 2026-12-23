// Invented heat supply tiles for the browser tests, which run without a backend. Every tile is
// covered completely by one area, so the same bytes are valid for every position. Tiles of the highest
// zoom level also have the label point of a planned area, in their middle.

// Between Berlin and Hamburg; tiles east of it get the Berlin area, the others the Hamburg area.
const BORDER_LONGITUDE = 11.9

const AREA_LAYER = 'heat_supply_areas'
const LABEL_LAYER = 'heat_supply_area_labels'
const MAX_ZOOM = 14
const TILE_EXTENT = 4096
// The area reaches over the edges of the tile like in the real tiles, so that they are not outlined.
const BUFFER = 64

type Properties = Readonly<Record<string, string | number>>

const BERLIN_AREA: Properties = {
  city: 'BERLIN',
  category_2025: 'NO_INFORMATION',
  category_2030: 'HEAT_NETWORK_POSSIBLE',
  category_2035: 'DECENTRALISED',
  category_2040: 'HEAT_NETWORK_PLANNED',
  expected_from_2040: 2035,
  expected_until_2040: 2040,
  category_2045: 'HEAT_NETWORK_EXISTING',
}

const HAMBURG_AREA: Properties = { city: 'HAMBURG', category_2040: 'HEAT_NETWORK_EXISTING' }

/** The TileJSON of the API with tile URLs on the given origin. */
export function heatSupplyTileJson(origin: string) {
  return {
    tilejson: '3.0.0',
    tiles: [`${origin}/api/v1/heat-supply-tiles/e2e/{z}/{x}/{y}.mvt`],
    minzoom: 9,
    maxzoom: MAX_ZOOM,
    vector_layers: [AREA_LAYER, LABEL_LAYER].map((id) => ({ id, fields: {} })),
  }
}

/** The tile with the area of the city that is nearer to the tile. */
export function heatSupplyTile(zoom: number, x: number): Buffer {
  const longitude = ((x + 0.5) / 2 ** zoom) * 360 - 180
  const area = longitude > BORDER_LONGITUDE ? BERLIN_AREA : HAMBURG_AREA
  const hasLabel = zoom === MAX_ZOOM && Object.values(area).includes('HEAT_NETWORK_PLANNED')
  return Buffer.from([
    ...encodeLayer(AREA_LAYER, POLYGON, squareGeometry(), area),
    ...(hasLabel ? encodeLayer(LABEL_LAYER, POINT, middlePoint(), area) : []),
  ])
}

// --- Mapbox Vector Tile 2.1: only what layers with one feature need ---

const VARINT = 0
const LENGTH_DELIMITED = 2
const POINT = 1
const POLYGON = 3

function encodeLayer(name: string, type: number, geometry: readonly number[], properties: Properties): number[] {
  const entries = Object.entries(properties)
  const feature = [
    ...bytesField(2, entries.flatMap((_, index) => [...varint(index), ...varint(index)])),
    ...numberField(3, type),
    ...bytesField(4, geometry.flatMap(varint)),
  ]
  const layer = [
    ...numberField(15, 2),
    ...textField(1, name),
    ...bytesField(2, feature),
    ...entries.flatMap(([key]) => textField(3, key)),
    ...entries.flatMap(([, value]) =>
      bytesField(4, typeof value === 'string' ? textField(1, value) : numberField(5, value)),
    ),
    ...numberField(5, TILE_EXTENT),
  ]
  return bytesField(3, layer)
}

/** Commands of a clockwise square over the whole tile. */
function squareGeometry(): number[] {
  const side = TILE_EXTENT + 2 * BUFFER
  const moveTo = command(1, 1)
  const lineTo = command(2, 3)
  const closePath = command(7, 1)
  return [moveTo, ...[-BUFFER, -BUFFER].map(zigzag), lineTo, ...[side, 0, 0, side, -side, 0].map(zigzag), closePath]
}

function middlePoint(): number[] {
  return [command(1, 1), ...[TILE_EXTENT / 2, TILE_EXTENT / 2].map(zigzag)]
}

function command(id: number, count: number): number {
  return (count << 3) | id
}

function zigzag(value: number): number {
  return (value << 1) ^ (value >> 31)
}

function varint(value: number): number[] {
  return value < 0x80 ? [value] : [(value & 0x7f) | 0x80, ...varint(value >>> 7)]
}

function numberField(field: number, value: number): number[] {
  return [...varint((field << 3) | VARINT), ...varint(value)]
}

function bytesField(field: number, bytes: readonly number[]): number[] {
  return [...varint((field << 3) | LENGTH_DELIMITED), ...varint(bytes.length), ...bytes]
}

function textField(field: number, text: string): number[] {
  return bytesField(field, [...Buffer.from(text)])
}
