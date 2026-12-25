import { FALLBACK_LANGUAGE, type Language } from './languages.ts'

// An ISO date without a time is midnight in UTC, so it is formatted in UTC to keep the day.
const FORMATS: Readonly<Record<Language, Intl.DateTimeFormat>> = {
  de: new Intl.DateTimeFormat('de-DE', { dateStyle: 'medium', timeZone: 'UTC' }),
  en: new Intl.DateTimeFormat('en-GB', { dateStyle: 'long', timeZone: 'UTC' }),
}

/** Formats a date like "2026-12-24" for the reader: "24 December 2026" or "24.12.2026". */
export function formatDate(isoDate: string, language: string): string {
  const format = FORMATS[language as Language] ?? FORMATS[FALLBACK_LANGUAGE]
  return format.format(new Date(isoDate))
}
