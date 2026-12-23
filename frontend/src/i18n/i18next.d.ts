import 'i18next'
import type { en } from './locales/en.ts'

// Lets t() accept only keys of the English source catalog (ADR-0014).
declare module 'i18next' {
  interface CustomTypeOptions {
    resources: { translation: typeof en }
  }
}
