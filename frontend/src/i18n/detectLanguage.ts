import { FALLBACK_LANGUAGE, type Language, SUPPORTED_LANGUAGES } from './languages.ts'

/**
 * Picks the user interface language from the browser's preferred languages
 * (`navigator.languages`): the first entry whose primary subtag is supported wins, compared
 * without regard to case. Falls back to English. Stores nothing (ADR-0014).
 */
export function detectLanguage(languages: readonly string[] | undefined): Language {
  const primarySubtags = (languages ?? []).map((tag) => tag.split('-')[0].toLowerCase())
  return primarySubtags.find(isSupported) ?? FALLBACK_LANGUAGE
}

function isSupported(subtag: string): subtag is Language {
  return (SUPPORTED_LANGUAGES as readonly string[]).includes(subtag)
}
