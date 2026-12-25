import type { ReactNode } from 'react'
import { useTranslation } from 'react-i18next'
import type { FactSource } from '../api/types.ts'
import { formatDate } from '../i18n/formatDate.ts'
import { datasetUrlOf, DL_DE_BY_2_0 } from '../sources.ts'

interface SourceNoteProps {
  readonly source: FactSource
}

/** Source of a shown value with its license, dataset and data date (NFR-006, NFR-011). */
export function SourceNote({ source }: SourceNoteProps) {
  const { t, i18n } = useTranslation()
  const { attributionText, licenseName, licenseUrl, dataDate, dataDateKind } = source
  const datasetUrl = datasetUrlOf(source.sourceId)
  const licenseLabel = licenseUrl === DL_DE_BY_2_0.url ? DL_DE_BY_2_0.label : licenseName

  return (
    <p className="source-note">
      {t('source.label')} {attributionText && <>{attributionText}, </>}
      <ExternalLink url={licenseUrl}>{licenseLabel}</ExternalLink>
      {datasetUrl && (
        <>
          , <ExternalLink url={datasetUrl}>{t('map.attribution.dataset')}</ExternalLink>
        </>
      )}
      , {t('map.attribution.modified')}. {t(`source.date.${dataDateKind}`, { date: formatDate(dataDate, i18n.language) })}
    </p>
  )
}

function ExternalLink({ url, children }: { readonly url: string; readonly children: ReactNode }) {
  return (
    <a href={url} target="_blank" rel="noopener noreferrer">
      {children}
    </a>
  )
}
