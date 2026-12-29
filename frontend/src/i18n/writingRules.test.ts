import { describe, expect, it } from 'vitest'
import { findTexts, textsOf } from '../test/catalogTexts.ts'
import { de } from './locales/de.ts'
import { en } from './locales/en.ts'

// The writing rules of docs/brand.md that a test can check (#189). The direct address of the user is checked by
// neutralWording.test.ts. \b knows only ASCII letters, so the word limits are written with Unicode letters.
const GERMAN_WE = /(?<!\p{L})(?:wir|uns|unse?re?[mnrs]?)(?!\p{L})/iu
const ENGLISH_WE = /(?<!\p{L})(?:we|us|ours?)(?!\p{L})/iu

const EXCLAMATION_MARK = /!/

const GERMAN_REPLACED_TERM =
  /Wärmegebiet|dezentral|Genehmigung|Baualter|keine Informationen|Informationen vor(?!\p{L})|keine Angaben|nicht verfügbar|nicht erreichbar|(?<!\p{L})(?:Block(?:e?s)?|Blöcken?)(?!\p{L})/iu
const ENGLISH_REPLACED_TERM =
  /heat supply area|decentralised|permission|building age(?!\p{L})|unavailable|geothermal use(?!\p{L})|specialist(?! compan(?:y|ies))/iu

const ERROR_KEY = /(?:failed|Failed|unavailable)$/
const GERMAN_PLEASE = /(?<!\p{L})Bitte(?!\p{L})/u
const ENGLISH_PLEASE = /(?<!\p{L})Please(?!\p{L})/u

/** Finds the error messages that do not say what helps now, each as "key: text". */
function findErrorsWithoutHelp(catalog: unknown, please: RegExp): string[] {
  return textsOf(catalog)
    .filter(({ key, text }) => ERROR_KEY.test(key) && !please.test(text))
    .map(({ key, text }) => `${key}: ${text}`)
}

describe('writing rules of the catalogs (US-705, #189)', () => {
  it.each([
    { rule: 'says "we"', language: 'German', catalog: de, pattern: GERMAN_WE },
    { rule: 'says "we"', language: 'English', catalog: en, pattern: ENGLISH_WE },
    { rule: 'has an exclamation mark', language: 'German', catalog: de, pattern: EXCLAMATION_MARK },
    { rule: 'has an exclamation mark', language: 'English', catalog: en, pattern: EXCLAMATION_MARK },
    { rule: 'uses a replaced term', language: 'German', catalog: de, pattern: GERMAN_REPLACED_TERM },
    { rule: 'uses a replaced term', language: 'English', catalog: en, pattern: ENGLISH_REPLACED_TERM },
  ])('given the $language catalog, when all texts are checked, then none $rule', ({ rule, catalog, pattern }) => {
    const found = findTexts(catalog, pattern)

    expect(found, `Not allowed, a text ${rule}:\n${found.join('\n')}`).toEqual([])
  })

  it.each([
    { language: 'German', catalog: de, please: GERMAN_PLEASE },
    { language: 'English', catalog: en, please: ENGLISH_PLEASE },
  ])('given the $language catalog, when its error messages are checked, then each says what helps now', ({ catalog, please }) => {
    const found = findErrorsWithoutHelp(catalog, please)

    expect(found, `Error messages that do not say what helps now:\n${found.join('\n')}`).toEqual([])
  })

  it('given the catalog, when its error messages are collected, then all spellings of the keys are included', () => {
    const errorKeys = textsOf(en).flatMap(({ key }) => (ERROR_KEY.test(key) ? [key] : []))

    expect(errorKeys).toEqual(expect.arrayContaining(['map.failed', 'map.addressFailed', 'search.unavailable']))
  })

  it('given a nested text against a rule, when the catalog is checked, then the finding names key path and text', () => {
    const catalog = { map: { title: 'Karte', hint: { zoom: 'Wir zeigen Gebiete.' } } }

    expect(findTexts(catalog, GERMAN_WE)).toEqual(['map.hint.zoom: Wir zeigen Gebiete.'])
  })

  it('given error messages with and without help, when checked, then only those without help are found with key path and text', () => {
    const catalog = {
      title: 'Map',
      map: { failed: 'Not loaded.', addressFailed: 'Not found.' },
      search: { unavailable: 'Not working.', failed: 'Not working. Please try again later.' },
    }

    expect(findErrorsWithoutHelp(catalog, ENGLISH_PLEASE)).toEqual([
      'map.failed: Not loaded.',
      'map.addressFailed: Not found.',
      'search.unavailable: Not working.',
    ])
  })

  it.each([
    { rule: 'German "we"', pattern: GERMAN_WE, text: 'Wir zeigen Daten.' },
    { rule: 'German "we"', pattern: GERMAN_WE, text: 'Deshalb zeigen wir die Fläche nicht an.' },
    { rule: 'German "we"', pattern: GERMAN_WE, text: 'Daten von uns' },
    { rule: 'German "we"', pattern: GERMAN_WE, text: 'unser Wärmeplan' },
    { rule: 'German "we"', pattern: GERMAN_WE, text: 'nach unseren Regeln' },
    { rule: 'English "we"', pattern: ENGLISH_WE, text: 'We have modified the data.' },
    { rule: 'English "we"', pattern: ENGLISH_WE, text: 'Therefore we do not show it.' },
    { rule: 'English "we"', pattern: ENGLISH_WE, text: 'Contact us.' },
    { rule: 'English "we"', pattern: ENGLISH_WE, text: 'our rules' },
    { rule: 'English "we"', pattern: ENGLISH_WE, text: 'The rules are ours.' },
    { rule: 'exclamation mark', pattern: EXCLAMATION_MARK, text: 'Jetzt wechseln!' },
    { rule: 'German replaced term', pattern: GERMAN_REPLACED_TERM, text: 'Die Wärmegebiete' },
    { rule: 'German replaced term', pattern: GERMAN_REPLACED_TERM, text: 'Dezentrale Versorgung' },
    { rule: 'German replaced term', pattern: GERMAN_REPLACED_TERM, text: 'Genehmigung von Erdwärme' },
    { rule: 'German replaced term', pattern: GERMAN_REPLACED_TERM, text: 'Gebäudetyp und Baualter' },
    { rule: 'German replaced term', pattern: GERMAN_REPLACED_TERM, text: 'Luft: keine Informationen' },
    { rule: 'German replaced term', pattern: GERMAN_REPLACED_TERM, text: 'Dazu liegen Informationen vor.' },
    { rule: 'German replaced term', pattern: GERMAN_REPLACED_TERM, text: 'Dazu gibt es keine Angaben.' },
    { rule: 'German replaced term', pattern: GERMAN_REPLACED_TERM, text: 'derzeit nicht verfügbar' },
    { rule: 'German replaced term', pattern: GERMAN_REPLACED_TERM, text: 'gerade nicht erreichbar' },
    { rule: 'German replaced term', pattern: GERMAN_REPLACED_TERM, text: 'in keinem Block dieser Daten' },
    { rule: 'English replaced term', pattern: ENGLISH_REPLACED_TERM, text: 'The heat supply areas' },
    { rule: 'English replaced term', pattern: ENGLISH_REPLACED_TERM, text: 'Decentralised supply' },
    { rule: 'English replaced term', pattern: ENGLISH_REPLACED_TERM, text: 'Permission for geothermal energy' },
    { rule: 'English replaced term', pattern: ENGLISH_REPLACED_TERM, text: 'building type and building age' },
    { rule: 'English replaced term', pattern: ENGLISH_REPLACED_TERM, text: 'currently unavailable' },
    { rule: 'English replaced term', pattern: ENGLISH_REPLACED_TERM, text: 'information on geothermal use' },
    { rule: 'English replaced term', pattern: ENGLISH_REPLACED_TERM, text: 'A specialist can assess it.' },
  ])('given the text "$text", when checked for the $rule, then it is detected', ({ pattern, text }) => {
    expect(text).toMatch(pattern)
  })

  it.each([
    { rule: 'German "we"', pattern: GERMAN_WE, text: 'Das wird überwiegend so sein.' },
    { rule: 'German "we"', pattern: GERMAN_WE, text: 'unsicher und unseriös' },
    { rule: 'English "we"', pattern: ENGLISH_WE, text: 'The power of the west, used for an hour' },
    { rule: 'exclamation mark', pattern: EXCLAMATION_MARK, text: 'Fernwärme oder Wärmepumpe?' },
    { rule: 'German replaced term', pattern: GERMAN_REPLACED_TERM, text: 'Im nächstgelegenen Baublock' },
    { rule: 'German replaced term', pattern: GERMAN_REPLACED_TERM, text: 'Die Daten enthalten keine Angabe.' },
    { rule: 'German replaced term', pattern: GERMAN_REPLACED_TERM, text: 'Informationen der Stadt zur Erlaubnis' },
    { rule: 'English replaced term', pattern: ENGLISH_REPLACED_TERM, text: 'A specialist company can assess it.' },
    { rule: 'English replaced term', pattern: ENGLISH_REPLACED_TERM, text: 'Not permitted, a permit is needed' },
    { rule: 'English replaced term', pattern: ENGLISH_REPLACED_TERM, text: 'the areas of the heat plan' },
  ])('given the text "$text", when checked for the $rule, then it passes', ({ pattern, text }) => {
    expect(text).not.toMatch(pattern)
  })
})
