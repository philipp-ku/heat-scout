import { useTranslation } from 'react-i18next'

/** States that HeatScout gives orientation only (US-501). */
export function Disclaimer() {
  const { t } = useTranslation()

  return <p className="disclaimer">{t('disclaimer')}</p>
}
