import { describe, expect, it } from 'vitest'
import { formatNumber } from './formatNumber.ts'

describe('formatNumber', () => {
  it.each([
    { value: 4.8, en: '4.8', de: '4,8' },
    { value: 12, en: '12', de: '12' },
    { value: 12.04, en: '12', de: '12' },
    { value: 4.800000000000001, en: '4.8', de: '4,8' },
    { value: 0.4, en: '0.4', de: '0,4' },
    { value: 1234.56, en: '1,234.6', de: '1.234,6' },
  ])('given $value, when formatted with at most 1 decimal, then it reads "$en" in English and "$de" in German', ({ value, en, de }) => {
    expect(formatNumber(value, 'en', 1)).toBe(en)
    expect(formatNumber(value, 'de', 1)).toBe(de)
  })

  it.each([
    { value: 82.4, en: '82', de: '82' },
    { value: 82.5, en: '83', de: '83' },
    { value: 1234.4, en: '1,234', de: '1.234' },
    { value: 1234567, en: '1,234,567', de: '1.234.567' },
  ])('given $value, when formatted without decimals, then it is rounded and reads "$en" in English and "$de" in German', ({ value, en, de }) => {
    expect(formatNumber(value, 'en')).toBe(en)
    expect(formatNumber(value, 'de')).toBe(de)
  })

  it('given an unknown language, when formatted, then it reads as in English', () => {
    expect(formatNumber(1234.5, 'fr', 1)).toBe('1,234.5')
  })
})
