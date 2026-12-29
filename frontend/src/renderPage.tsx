import '@fontsource-variable/source-sans-3/wght.css'
import './styles/tokens.css'
import './styles/base.css'
import { type ReactNode, StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { detectLanguage } from './i18n/detectLanguage.ts'
import { initI18n } from './i18n/i18n.ts'

/** Renders the content of an HTML page in the language of the browser. */
export async function renderPage(content: ReactNode): Promise<void> {
  await initI18n(detectLanguage(navigator.languages))
  createRoot(document.getElementById('root')!).render(<StrictMode>{content}</StrictMode>)
}
