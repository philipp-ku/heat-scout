import { describe, expect, it } from 'vitest'
import { de } from './locales/de.ts'
import { en } from './locales/en.ts'

// \b knows only ASCII letters, so the word limits are written with Unicode letters.
const GERMAN_ADDRESS = /(?<!\p{L})(?:Sie|Ihnen|Ihr(?:e[mnrs]?)?)(?!\p{L})/u
const ENGLISH_ADDRESS = /(?<!\p{L})(?:you|yours?|yourself)(?!\p{L})/iu

interface CatalogText {
  key: string
  text: string
}

function textsOf(node: unknown, key = ''): CatalogText[] {
  if (typeof node === 'string') {
    return [{ key, text: node }]
  }
  if (typeof node !== 'object' || node === null) {
    throw new Error(`Unexpected value in the catalog at "${key}"`)
  }
  return Object.entries(node).flatMap(([name, child]) => textsOf(child, key === '' ? name : `${key}.${name}`))
}

function findDirectAddress(catalog: unknown, address: RegExp): string[] {
  return textsOf(catalog)
    .filter(({ text }) => address.test(text))
    .map(({ key, text }) => `${key}: ${text}`)
}

describe('neutral wording of the catalogs (US-705)', () => {
  it.each([
    { language: 'German', catalog: de, address: GERMAN_ADDRESS },
    { language: 'English', catalog: en, address: ENGLISH_ADDRESS },
  ])('given the $language catalog, when all texts are checked, then none addresses the user directly', ({ catalog, address }) => {
    const found = findDirectAddress(catalog, address)

    expect(found, `Texts that address the user directly:\n${found.join('\n')}`).toEqual([])
  })

  it.each([
    { language: 'German', catalog: de },
    { language: 'English', catalog: en },
  ])('given the $language catalog, when its texts are collected, then top-level and nested texts are included', ({ catalog }) => {
    const texts = textsOf(catalog)

    expect(texts).toContainEqual({ key: 'disclaimer', text: catalog.disclaimer })
    expect(texts).toContainEqual({ key: 'result.relation.CONTAINS', text: catalog.result.relation.CONTAINS })
  })

  it('given a nested text with a direct address, when the catalog is checked, then the finding names key path and text', () => {
    const catalog = { search: { label: 'Adresse', hint: { empty: 'Bitte geben Sie etwas ein.' } } }

    expect(findDirectAddress(catalog, GERMAN_ADDRESS)).toEqual(['search.hint.empty: Bitte geben Sie etwas ein.'])
  })

  it.each([
    'Bitte versuchen Sie es erneut.',
    'Sie ersetzt keine Beratung.',
    'Ob Ihr Gebäude passt',
    'Ihre Adresse',
    'zu Ihrem Gebäude',
    'für Ihren Baublock',
    'Gebiet Ihrer Adresse',
    'der Typ Ihres Gebäudes',
    'Wir zeigen Ihnen Daten.',
    '<strong>Ihre</strong> Adresse',
  ])('given the German text "%s", when checked, then the address is detected', (text) => {
    expect(text).toMatch(GERMAN_ADDRESS)
  })

  it.each([
    'Diese Adresse',
    'für diese Adresse',
    'die Gebäude und ihre Heizung',
    'weil sie zum Gebäude passt',
    'Siedlung',
    'Sieübergang',
    'ÜSie',
  ])('given the German text "%s", when checked, then it passes', (text) => {
    expect(text).not.toMatch(GERMAN_ADDRESS)
  })

  it.each(['Can you see it?', 'You can zoom in.', 'your address', 'Your address', 'YOUR address', 'The choice is yours.', 'Check it yourself.'])(
    'given the English text "%s", when checked, then the address is detected',
    (text) => {
      expect(text).toMatch(ENGLISH_ADDRESS)
    },
  )

  it.each(['This address', 'young buildings', 'Youth centre'])(
    'given the English text "%s", when checked, then it passes',
    (text) => {
      expect(text).not.toMatch(ENGLISH_ADDRESS)
    },
  )
})
