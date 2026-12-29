// Reads the values of a style sheet that belong into the central definition (US-703).

interface Declaration {
  readonly property: string
  readonly value: string
}

const COLOUR_FUNCTION = /^(?:rgba?|hsla?|hwb|lab|lch|oklab|oklch|color|color-mix|light-dark)\($/i
const COLOUR_KEYWORDS = ['transparent', 'currentcolor']
const GLOBAL_KEYWORDS = ['inherit', 'initial', 'unset', 'revert', 'revert-layer']

// Also matches local custom properties such as --gap, which would hide a value otherwise.
const CENTRAL_SIZE = /^(?:margin|padding)(?:-|$)|(?:gap|radius|font-size|font-family)$|^font$/
const SIZE_WORDS = new Set([...GLOBAL_KEYWORDS, 'auto', 'normal', 'var', 'calc', 'min', 'max', 'clamp', 'important'])

export function declarationsOf(css: string): Declaration[] {
  const withoutComments = css.replace(/\/\*[\s\S]*?\*\//g, ' ')
  // What ends with an opening brace is a selector such as `a:hover` or a media query.
  return [...withoutComments.matchAll(/([\w-]+)\s*:\s*([^;{}]+)(?=[;}])/g)].map(([, property, value]) => ({
    property: property.startsWith('--') ? property : property.toLowerCase(),
    value: value.trim(),
  }))
}

/** The declarations with a colour, font, radius or spacing that is written directly instead of with a token. */
export function directValues(css: string): string[] {
  return declarationsOf(css)
    .filter(({ property, value }) => hasColour(value) || (CENTRAL_SIZE.test(property) && hasSize(value)))
    .map(({ property, value }) => `${property}: ${value}`)
}

export function usedProperties(css: string): string[] {
  return declarationsOf(css).flatMap(({ value }) => [...value.matchAll(/var\(\s*(--[\w-]+)/g)].map(([, name]) => name))
}

function hasColour(value: string): boolean {
  const words = withoutPropertyNames(value).replace(/'[^']*'|"[^"]*"|url\([^)]*\)/g, ' ').match(/#[\da-f]+|[a-z][\w-]*\(?/gi) ?? []
  return words.some((word) => word.startsWith('#') || COLOUR_FUNCTION.test(word) || isNamedColour(word))
}

/** Asks the CSS parser of the test environment, so that no list of all colour names is needed. */
function isNamedColour(word: string): boolean {
  if ([...COLOUR_KEYWORDS, ...GLOBAL_KEYWORDS].includes(word.toLowerCase())) {
    return false
  }
  const { style } = document.createElement('span')
  style.color = word
  return style.color !== ''
}

function hasSize(value: string): boolean {
  const parts = withoutPropertyNames(value).match(/[\d.]+(?:[a-z]+|%)|[a-z][\w-]*|'[^']*'|"[^"]*"/gi) ?? []
  return parts.some((part) => parseFloat(part) !== 0 && !SIZE_WORDS.has(part.toLowerCase()))
}

function withoutPropertyNames(value: string): string {
  return value.replace(/--[\w-]+/g, '')
}
