import { describe, expect, it } from 'vitest'
import { detectLanguage } from './detectLanguage.ts'

describe('detectLanguage', () => {
  it.each([
    { languages: ['de-DE'], expected: 'de' },
    { languages: ['de'], expected: 'de' },
    { languages: ['de-AT', 'en'], expected: 'de' },
    { languages: ['en-GB', 'de-DE'], expected: 'en' },
  ])('given browser languages $languages, when detected, then it returns $expected', ({ languages, expected }) => {
    expect(detectLanguage(languages)).toBe(expected)
  })

  it('given an unsupported first language and German second, when detected, then the first supported language wins', () => {
    expect(detectLanguage(['fr-FR', 'de-DE'])).toBe('de')
  })

  it('given only unsupported languages, when detected, then it falls back to English', () => {
    expect(detectLanguage(['fr-FR'])).toBe('en')
  })

  it('given an empty list, when detected, then it falls back to English', () => {
    expect(detectLanguage([])).toBe('en')
  })

  it('given no navigator.languages, when detected, then it falls back to English', () => {
    expect(detectLanguage(undefined)).toBe('en')
  })

  it('given a language tag in other letter case, when detected, then it compares without regard to case', () => {
    expect(detectLanguage(['EN-us'])).toBe('en')
    expect(detectLanguage(['DE-de'])).toBe('de')
  })
})
