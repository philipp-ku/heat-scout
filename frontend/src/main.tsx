import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import App from './App.tsx'
import { detectLanguage } from './i18n/detectLanguage.ts'
import { initI18n } from './i18n/i18n.ts'

await initI18n(detectLanguage(navigator.languages))

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <App />
  </StrictMode>,
)
