// STUB (test-writer, #73): placeholder so that the shared test setup compiles and the existing
// tests keep running. It does NOT initialise i18next. The implementer replaces this file with
// the real setup (ADR-0014): catalogs en/de, fallbackLng 'en', supportedLngs ['de', 'en'],
// html lang following the active language, safe to call initI18n more than once.
import i18next from 'i18next'

export const i18n = i18next

export async function initI18n(_language: string): Promise<void> {
  // STUB: not implemented
}
