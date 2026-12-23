import { afterEach, describe, expect, it } from 'vitest'
import { i18n, initI18n } from './i18n.ts'

// The shared test setup initialises English; every test here restores it afterwards.
describe('i18n', () => {
  afterEach(async () => {
    await initI18n('en')
  })

  it('given German, when initialised, then the html lang is "de" and keys are translated to German', async () => {
    await initI18n('de')

    expect(document.documentElement.lang).toBe('de')
    expect(i18n.t('search.label')).toBe('Adresse')
  })

  it('given German is active, when the language changes to English, then the html lang follows to "en"', async () => {
    await initI18n('de')

    await i18n.changeLanguage('en')

    expect(document.documentElement.lang).toBe('en')
    expect(i18n.t('search.label')).toBe('Address')
  })

  it('given an unsupported language, when initialised, then it falls back to English texts and html lang "en"', async () => {
    await initI18n('fr')

    expect(document.documentElement.lang).toBe('en')
    expect(i18n.t('search.label')).toBe('Address')
  })

  describe('search texts', () => {
    it.each([
      { key: 'search.label', en: 'Address', de: 'Adresse' },
      {
        key: 'search.notFound',
        en: 'Address not found. HeatScout covers only Berlin and Hamburg so far.',
        de: 'Adresse nicht gefunden. HeatScout deckt bisher nur Berlin und Hamburg ab.',
      },
      {
        key: 'search.outsideCoverage',
        en: 'This address is outside Berlin and Hamburg. HeatScout covers only these two cities so far.',
        de: 'Diese Adresse liegt außerhalb von Berlin und Hamburg. HeatScout deckt bisher nur diese beiden Städte ab.',
      },
      {
        key: 'search.invalidInput',
        en: 'Please enter a street and house number.',
        de: 'Bitte geben Sie Straße und Hausnummer ein.',
      },
      {
        key: 'search.unavailable',
        en: 'The search is currently unavailable. Please try again later.',
        de: 'Die Suche ist gerade nicht erreichbar. Bitte versuchen Sie es später noch einmal.',
      },
    ] as const)('given key $key, when translated, then English and German texts match the catalogs', async ({ key, en, de }) => {
      await initI18n('en')
      expect(i18n.t(key)).toBe(en)

      await initI18n('de')
      expect(i18n.t(key)).toBe(de)
    })
  })
})
