import { afterEach, describe, expect, it, vi } from 'vitest'
import { formatDate } from './formatDate.ts'

describe('formatDate', () => {
  afterEach(() => {
    vi.unstubAllEnvs()
  })

  it.each([
    { isoDate: '2026-12-24', en: '24 December 2026', de: '24.12.2026' },
    { isoDate: '2026-01-01', en: '1 January 2026', de: '01.01.2026' },
    { isoDate: '2026-12-31', en: '31 December 2026', de: '31.12.2026' },
    { isoDate: '2026-03-01', en: '1 March 2026', de: '01.03.2026' },
    { isoDate: '2028-02-29', en: '29 February 2028', de: '29.02.2028' },
  ])('given $isoDate, when formatted, then it reads "$en" in English and "$de" in German', ({ isoDate, en, de }) => {
    expect(formatDate(isoDate, 'en')).toBe(en)
    expect(formatDate(isoDate, 'de')).toBe(de)
  })

  it.each([
    { timeZone: 'Pacific/Honolulu', offsetMinutes: 600 },
    { timeZone: 'Pacific/Kiritimati', offsetMinutes: -840 },
  ])('given a browser in $timeZone, when the first day of a year is formatted, then the day stays the same', ({ timeZone, offsetMinutes }) => {
    vi.stubEnv('TZ', timeZone)
    // Makes sure that the time zone of the test really changed.
    expect(new Date('2026-01-01').getTimezoneOffset()).toBe(offsetMinutes)

    expect(formatDate('2026-01-01', 'en')).toBe('1 January 2026')
    expect(formatDate('2026-01-01', 'de')).toBe('01.01.2026')
  })
})
