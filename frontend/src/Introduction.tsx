import { useTranslation } from 'react-i18next'
import './Introduction.css'

/** Tells first-time visitors what the page is for: the claim and one sentence (US-704). */
export function Introduction() {
  const { t } = useTranslation()

  return (
    <section className="introduction">
      <h1 className="introduction__claim">
        <span>{t('introduction.question')}</span> <span>{t('introduction.answer')}</span>
      </h1>
      <p className="introduction__text">{t('introduction.text')}</p>
    </section>
  )
}
