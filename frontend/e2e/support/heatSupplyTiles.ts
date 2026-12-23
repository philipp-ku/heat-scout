// Invented heat supply tiles for the browser tests, which run without a backend. Every tile is
// covered completely by one area, so the same bytes are valid for every zoom level and position.

// Between Berlin and Hamburg; tiles east of it get the Berlin area, the others the Hamburg area.
const BORDER_LONGITUDE = 11.9

const LAYER_NAME = 'heat_supply_areas'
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
    maxzoom: 14,
    vector_layers: [{ id: LAYER_NAME, fields: {} }],
  }
}

/** The tile with the area of the city that is nearer to the tile. */
export function heatSupplyTile(zoom: number, x: number): Buffer {
  const longitude = ((x + 0.5) / 2 ** zoom) * 360 - 180
  return encodeTile(longitude > BORDER_LONGITUDE ? BERLIN_AREA : HAMBURG_AREA)
}

// --- Mapbox Vector Tile 2.1: only what one polygon needs ---

const VARINT = 0
const LENGTH_DELIMITED = 2
const POLYGON = 3

function encodeTile(properties: Properties): Buffer {
  const entries = Object.entries(properties)
  const feature = [
    ...bytesField(2, entries.flatMap((_, index) => [...varint(index), ...varint(index)])),
    ...numberField(3, POLYGON),
    ...bytesField(4, squareGeometry().flatMap(varint)),
  ]
  const layer = [
    ...numberField(15, 2),
    ...textField(1, LAYER_NAME),
    ...bytesField(2, feature),
    ...entries.flatMap(([key]) => textField(3, key)),
    ...entries.flatMap(([, value]) =>
      bytesField(4, typeof value === 'string' ? textField(1, value) : numberField(5, value)),
    ),
    ...numberField(5, TILE_EXTENT),
  ]
  return Buffer.from(bytesField(3, layer))
}

/** Commands of a clockwise square over the whole tile. */
function squareGeometry(): number[] {
  const side = TILE_EXTENT + 2 * BUFFER
  const command = (id: number, count: number) => (count << 3) | id
  const moveTo = command(1, 1)
  const lineTo = command(2, 3)
  const closePath = command(7, 1)
  return [moveTo, ...[-BUFFER, -BUFFER].map(zigzag), lineTo, ...[side, 0, 0, side, -side, 0].map(zigzag), closePath]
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
