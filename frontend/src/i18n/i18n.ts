import i18next from 'i18next'
import { initReactI18next } from 'react-i18next'
import { FALLBACK_LANGUAGE, SUPPORTED_LANGUAGES } from './languages.ts'
import { de } from './locales/de.ts'
import { en } from './locales/en.ts'

export const i18n = i18next

/**
 * Initialises i18next with the bundled catalogs on the first call and switches the language on
 * later calls. The `lang` attribute of the html element follows the active language (ADR-0014).
 */
export async function initI18n(language: string): Promise<void> {
  if (i18n.isInitialized) {
    await i18n.changeLanguage(language)
    return
  }
  i18n.on('languageChanged', updateDocumentLanguage)
  await i18n.use(initReactI18next).init({
    resources: { de: { translation: de }, en: { translation: en } },
    lng: language,
    fallbackLng: FALLBACK_LANGUAGE,
    supportedLngs: [...SUPPORTED_LANGUAGES],
    interpolation: { escapeValue: false },
  })
}

function updateDocumentLanguage(): void {
  document.documentElement.lang = i18n.resolvedLanguage ?? FALLBACK_LANGUAGE
}
