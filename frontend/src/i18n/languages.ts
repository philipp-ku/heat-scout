// Languages of the user interface (ADR-0014). Adding a language means adding it here and
// adding its catalog in i18n.ts.
export const SUPPORTED_LANGUAGES = ['de', 'en'] as const

export type Language = (typeof SUPPORTED_LANGUAGES)[number]

export const FALLBACK_LANGUAGE: Language = 'en'
