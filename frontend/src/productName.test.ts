import { describe, expect, it } from 'vitest'
import indexPage from '../index.html?raw'
import sourcesPage from '../sources.html?raw'
import { de } from './i18n/locales/de.ts'
import { en } from './i18n/locales/en.ts'
import { textsOf } from './test/catalogTexts.ts'

const OLD_NAME = /heatscout/i

function findOldName(catalog: unknown): string[] {
  return textsOf(catalog)
    .filter(({ text }) => OLD_NAME.test(text))
    .map(({ key, text }) => `${key}: ${text}`)
}

function titleOf(page: string): string {
  return new DOMParser().parseFromString(page, 'text/html').title
}

describe('product name (US-701)', () => {
  it.each([
    { language: 'German', catalog: de },
    { language: 'English', catalog: en },
  ])('given the $language catalog, when all texts are checked, then none contains the old name', ({ catalog }) => {
    const found = findOldName(catalog)

    expect(found, `Texts with the old name:\n${found.join('\n')}`).toEqual([])
  })

  it.each([
    { file: 'index.html', page: indexPage, title: 'MyHeatPlan' },
    { file: 'sources.html', page: sourcesPage, title: 'Data sources – MyHeatPlan' },
  ])('given $file, when its title is read, then it is "$title" without the old name', ({ file, page, title }) => {
    const found = titleOf(page)

    expect(found, `Title of ${file}: ${found}`).not.toMatch(OLD_NAME)
    expect(found).toBe(title)
  })

  it.each(['HeatScout', 'heatscout', 'HEATSCOUT'])(
    'given a nested text with "%s", when the catalog is checked, then the finding names key path and text',
    (name) => {
      const catalog = { title: 'MyHeatPlan', search: { notFound: `${name} covers only Berlin.` } }

      expect(findOldName(catalog)).toEqual([`search.notFound: ${name} covers only Berlin.`])
    },
  )

  it('given a page with the old name in its title, when the title is read, then the old name is detected', () => {
    expect(titleOf('<html><head><title>Data sources – HeatScout</title></head></html>')).toMatch(OLD_NAME)
  })
})
