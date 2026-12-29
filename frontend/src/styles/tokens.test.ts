import { describe, expect, it } from 'vitest'
import { CATEGORY_STYLES } from '../map/categoryStyles.ts'
import { contrastRatio, type Rgb } from '../test/contrastRatio.ts'
import { declarationsOf, directValues, usedProperties } from '../test/styleSheets.ts'

const TOKENS_FILE = './tokens.css'

const styleSheets = import.meta.glob<string>('../**/*.css', { query: '?raw', import: 'default', eager: true })
const licences = import.meta.glob<string>('../../public/licenses/*.txt', { query: '?raw', import: 'default', eager: true })

const tokens = new Map(declarationsOf(styleSheets[TOKENS_FILE] ?? '').map(({ property, value }) => [property, value]))
const otherSheets = Object.entries(styleSheets)
  .filter(([file]) => file !== TOKENS_FILE)
  .map(([file, css]) => ({ file, css }))

/** The colour of a token or of a hexadecimal value. */
function rgbOf(colour: string): Rgb {
  const value = colour.startsWith('--') ? tokens.get(colour) : colour
  if (!/^#(?:[\da-f]{3}|[\da-f]{6})$/i.test(value ?? '')) {
    throw new Error(`${colour} is not defined as an opaque hexadecimal colour in tokens.css: ${value}`)
  }
  const digits = value!.slice(1)
  const [red, green, blue] = digits.match(digits.length === 3 ? /./g : /../g)!.map((hex) => parseInt(hex.padStart(2, hex), 16))
  return [red, green, blue]
}

describe('central style definition (US-703)', () => {
  it('given the brand, when the tokens are read, then the brand colour is the brand blue (AC2)', () => {
    expect(tokens.get('--color-brand')).toBe('#174a8c')
  })

  it('given the source files, when the style sheets are collected, then those of the app are found', () => {
    expect(otherSheets.map(({ file }) => file)).toContain('../App.css')
  })

  it.each(otherSheets)('given $file, when it is checked, then colours, fonts, radii and spacing come from the tokens (AC1)', ({ css }) => {
    expect(directValues(css)).toEqual([])
  })

  it.each(Object.entries(styleSheets))('given %s, when it uses a custom property, then the property is defined (AC1)', (_file, css) => {
    const defined = [...tokens.keys(), ...declarationsOf(css).map(({ property }) => property)]

    expect(usedProperties(css).filter((name) => !defined.includes(name))).toEqual([])
  })

  it('#187 AC4: given the tokens, when all style sheets are read, then every token is used', () => {
    const used = new Set(Object.values(styleSheets).flatMap(usedProperties))

    expect([...tokens.keys()].filter((name) => name.startsWith('--') && !used.has(name))).toEqual([])
  })

  it.each([
    { foreground: '--color-text', background: '--color-surface', minimum: 4.5 },
    { foreground: '--color-text', background: '--color-hover', minimum: 4.5 },
    { foreground: '--color-text', background: '--color-selected', minimum: 4.5 },
    { foreground: '--color-text-muted', background: '--color-surface', minimum: 4.5 },
    { foreground: '--color-on-brand', background: '--color-brand', minimum: 4.5 },
    // Links; the keyboard focus has the same colours and needs only 3:1.
    { foreground: '--color-brand', background: '--color-surface', minimum: 4.5 },
    { foreground: '--color-control-border', background: '--color-surface', minimum: 3 },
  ])('given $foreground on $background, when compared, then the contrast is at least $minimum:1 (AC4)', ({ foreground, background, minimum }) => {
    expect(contrastRatio(rgbOf(foreground), rgbOf(background))).toBeGreaterThanOrEqual(minimum)
  })

  it.each(['--color-brand', '--color-on-brand', '--color-control-border', '--color-hover', '--color-selected'])(
    'given the control colour %s, when compared with the map categories, then none has the same colour (AC5)',
    (token) => {
      const mapColours = Object.values(CATEGORY_STYLES).flatMap((style) => (style.kind === 'solid' ? [rgbOf(style.color)] : []))

      expect(mapColours).not.toContainEqual(rgbOf(token))
    },
  )

  it('given the self-hosted typeface, when the served files are read, then its licence text is one of them (AC3)', () => {
    expect(licences['../../public/licenses/source-sans-3.txt']).toMatch(/SIL OPEN FONT LICENSE Version 1\.1/i)
  })
})

// Without these, the check of the style sheets could pass only because it recognises nothing.
describe('check for directly written values', () => {
  it.each([
    'color: #fff',
    'background: rgb(255 255 255 / 95%)',
    'border: 1px solid hsl(0 0% 50%)',
    'color: white',
    'border-top: 1px solid RebeccaPurple',
    'color: var(--color-text, #000)',
    'font-size: 12px',
    'font-size: small',
    'font-family: system-ui, sans-serif',
    'font: 600 1rem sans-serif',
    'border-radius: 4px',
    'border-top-left-radius: 50%',
    'padding: 0.5rem',
    'margin: 0 auto 1rem',
    'margin-top: calc(var(--space-small) + 3px)',
    'gap: var(--space-small) 1rem',
    '--gap: 1rem',
  ])('given "%s", when checked, then it is found', (declaration) => {
    expect(directValues(`.box { ${declaration}; }`)).toEqual([declaration])
    expect(directValues(`@media (max-width: 50rem) { .box:hover { ${declaration} } }`)).toEqual([declaration])
  })

  it.each([
    'color: var(--color-white)',
    'color: currentColor',
    'background: none',
    'background: transparent',
    'border: 1px solid var(--color-line)',
    'font: inherit',
    'font-family: var(--font-family)',
    'border-radius: var(--radius-card) 0 0 var(--radius-card)',
    'margin: 0 auto',
    'margin-top: calc(-1 * var(--space-small))',
    '--gap: var(--space-small)',
    'width: 5.5rem',
    'outline-offset: -2px',
    "grid-template: 'red' auto",
  ])('given "%s", when checked, then it passes', (declaration) => {
    expect(directValues(`.box { ${declaration}; }`)).toEqual([])
  })

  it('given colours and sizes in comments and class names, when checked, then they are ignored', () => {
    expect(directValues('/* color: #fff; padding: 1rem; */ .white, .red:hover { margin: 0; }')).toEqual([])
  })
})
