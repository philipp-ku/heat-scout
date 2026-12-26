import { FALLBACK_LANGUAGE, type Language } from './languages.ts'

const LOCALES: Readonly<Record<Language, string>> = { de: 'de-DE', en: 'en-GB' }

/** Formats a number for the reader with at most the given decimals: "1,234.5" or "1.234,5". */
export function formatNumber(value: number, language: string, maximumFractionDigits = 0): string {
  const locale = LOCALES[language as Language] ?? LOCALES[FALLBACK_LANGUAGE]
  return new Intl.NumberFormat(locale, { maximumFractionDigits }).format(value)
}
