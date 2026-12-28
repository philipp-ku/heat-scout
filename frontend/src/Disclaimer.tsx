import { useTranslation } from 'react-i18next'
import { ExternalLink } from './ExternalLink.tsx'

/** States that MyHeatPlan gives orientation only (US-501) and links the page with all data sources (US-502). */
export function Disclaimer() {
  const { t } = useTranslation()

  return (
    <p className="disclaimer">
      {t('disclaimer')} <ExternalLink url="/sources.html">{t('sourcesPage.title')}</ExternalLink>
    </p>
  )
}
