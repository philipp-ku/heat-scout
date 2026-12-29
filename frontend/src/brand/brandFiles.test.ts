import { describe, expect, it } from 'vitest'
import indexPage from '../../index.html?raw'
import sourcesPage from '../../sources.html?raw'
import { declarationsOf, usedProperties } from '../test/styleSheets.ts'
import { H_PATH, M_PATH, SYMBOL_VIEW_BOX } from '../test/symbolShape.ts'

// Reading the files through import.meta.glob makes a missing file a failed test instead of a failed import.
const publicTexts = import.meta.glob<string>('../../public/*.{svg,webmanifest}', { query: '?raw', import: 'default', eager: true })
const publicImages = import.meta.glob<string>('../../public/*.png', { query: '?inline', import: 'default', eager: true })
const logos = import.meta.glob<string>('../../../docs/brand/*.svg', { query: '?raw', import: 'default', eager: true })
const styleSheets = import.meta.glob<string>('../**/*.css', { query: '?raw', import: 'default', eager: true })

const ACCENT_TOKEN = '--color-logo-accent'
const BRAND_BLUE = '#174a8c'
const LOGO_ORANGE = '#ff9b63'
const WHITE = /^#(?:fff|ffffff)$/i
const HEX_COLOUR = /^#(?:[\da-f]{3}|[\da-f]{6})$/i

interface Manifest {
  readonly icons: readonly { readonly src: string; readonly sizes: string; readonly type: string; readonly purpose?: string }[]
}

function read(files: Readonly<Record<string, string>>, path: string): string {
  const content = files[path]
  if (content === undefined) {
    throw new Error(`${path} is missing`)
  }
  return content
}

function readLogo(file: string): Document {
  return parseSvg(read(logos, `../../../docs/brand/${file}`))
}

function readFavicon(): Document {
  return parseSvg(read(publicTexts, '../../public/favicon.svg'))
}

function readManifest(): Manifest {
  return JSON.parse(read(publicTexts, '../../public/site.webmanifest')) as Manifest
}

function parseSvg(svg: string): Document {
  return new DOMParser().parseFromString(svg, 'image/svg+xml')
}

/** The value of an attribute that an element has itself or inherits from a group. */
function inherited(element: Element, attribute: string): string | null | undefined {
  return element.closest(`[${attribute}]`)?.getAttribute(attribute)
}

function shapeOf(svg: Document) {
  return {
    viewBox: svg.documentElement.getAttribute('viewBox'),
    lines: [...svg.querySelectorAll('path')].map((path) => ({
      d: path.getAttribute('d'),
      width: inherited(path, 'stroke-width'),
      cap: inherited(path, 'stroke-linecap'),
      join: inherited(path, 'stroke-linejoin'),
      fill: inherited(path, 'fill'),
    })),
  }
}

function coloursOf(svg: Document): (string | null | undefined)[] {
  return [...svg.querySelectorAll('path')].map((path) => inherited(path, 'stroke'))
}

/** Reads the size from the IHDR chunk, which always comes first in a PNG file. */
function pngSize(path: string): string {
  const base64 = read(publicImages, `../../public${path}`).split(',')[1]
  const header = new DataView(Uint8Array.from(atob(base64), (character) => character.charCodeAt(0)).buffer)
  return `${header.getUint32(16)}x${header.getUint32(20)}`
}

describe('logo versions (US-702 AC4)', () => {
  it.each([
    { file: 'favicon.svg', readSvg: readFavicon },
    ...['logo-light.svg', 'logo-dark.svg', 'logo-single-colour.svg'].map((file) => ({ file, readSvg: () => readLogo(file) })),
  ])('given $file, when it is read, then its symbol has the agreed shape', ({ readSvg }) => {
    const line = { cap: 'round', join: 'round', fill: 'none' }

    expect(shapeOf(readSvg())).toEqual({
      viewBox: SYMBOL_VIEW_BOX,
      lines: [
        { d: M_PATH, width: '8', ...line },
        { d: H_PATH, width: '7', ...line },
      ],
    })
  })

  it('given the version for light backgrounds, when it is read, then the M is blue and the H orange', () => {
    expect(coloursOf(readLogo('logo-light.svg'))).toEqual([BRAND_BLUE, LOGO_ORANGE])
  })

  it('given the version for dark backgrounds, when it is read, then the M is white and the H orange', () => {
    expect(coloursOf(readLogo('logo-dark.svg'))).toEqual([expect.stringMatching(WHITE), LOGO_ORANGE])
  })

  it('given the single-colour version, when it is read, then M and H have the same colour', () => {
    const [colourOfM, colourOfH] = coloursOf(readLogo('logo-single-colour.svg'))

    expect(colourOfM).toBeTruthy()
    expect(colourOfH).toBe(colourOfM)
  })

  it.each(['logo-light.svg', 'logo-dark.svg', 'logo-single-colour.svg'])('given %s, when it is read, then it has no metadata', (file) => {
    const svg = readLogo(file)

    expect([...svg.querySelectorAll('*')].map(({ localName }) => localName).filter((name) => !['svg', 'g', 'path'].includes(name))).toEqual([])
    expect(read(logos, `../../../docs/brand/${file}`)).not.toContain('<!--')
  })
})

describe('logo orange (US-702)', () => {
  it('given the tokens, when they are read, then the accent of the logo is the logo orange', () => {
    expect(declarationsOf(read(styleSheets, '../styles/tokens.css'))).toContainEqual({ property: ACCENT_TOKEN, value: LOGO_ORANGE })
  })

  it('given all style sheets, when they are checked, then only that of the logo uses the orange', () => {
    const users = Object.entries(styleSheets).filter(([, css]) => usedProperties(css).includes(ACCENT_TOKEN))

    expect(users.map(([file]) => file)).toEqual(['./Brand.css'])
  })
})

describe('icons of the pages (US-702 AC2, AC3)', () => {
  it.each([
    { file: 'index.html', page: indexPage },
    { file: 'sources.html', page: sourcesPage },
  ])('given $file, when its links are read, then it refers to the browser tab icon, the Apple icon and the manifest', ({ page }) => {
    const links = [...new DOMParser().parseFromString(page, 'text/html').querySelectorAll('link')]
    const hrefsOf = (rel: string) => links.filter((link) => link.rel === rel).map((link) => link.getAttribute('href'))

    expect({ icon: hrefsOf('icon'), apple: hrefsOf('apple-touch-icon'), manifest: hrefsOf('manifest') }).toEqual({
      icon: ['/favicon.svg'],
      apple: ['/apple-touch-icon.png'],
      manifest: ['/site.webmanifest'],
    })
  })

  it('given the Apple icon, when its size is read, then it is 180 x 180 px', () => {
    expect(pngSize('/apple-touch-icon.png')).toBe('180x180')
  })

  it('given the manifest, when it is read, then it names the app and opens it as a normal page', () => {
    expect(readManifest()).toMatchObject({
      name: 'MyHeatPlan',
      short_name: 'MyHeatPlan',
      start_url: '/',
      display: 'browser',
      theme_color: expect.stringMatching(HEX_COLOUR),
      background_color: expect.stringMatching(HEX_COLOUR),
    })
  })

  it('given the manifest, when its icons are read, then every file is a PNG of the declared size', () => {
    const { icons } = readManifest()

    expect(icons.map(({ src }) => pngSize(src))).toEqual(icons.map(({ sizes }) => sizes))
    expect(icons.filter(({ type }) => type !== 'image/png')).toEqual([])
  })

  it.each([
    { src: '/icon-192.png', sizes: '192x192' },
    { src: '/icon-512.png', sizes: '512x512' },
  ])('given the manifest, when $src is looked up, then it is listed for plain and for masked icons', ({ src, sizes }) => {
    const entries = readManifest().icons.filter((icon) => icon.src === src && icon.sizes === sizes)

    expect(entries.flatMap(({ purpose }) => purpose?.split(' ') ?? ['any']).toSorted()).toEqual(['any', 'maskable'])
  })
})
