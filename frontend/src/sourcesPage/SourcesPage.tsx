import { useEffect, useId } from 'react'
import { useTranslation } from 'react-i18next'
import { Brand } from '../brand/Brand.tsx'
import { ExternalLink } from '../ExternalLink.tsx'
import { type ListedSource, SOURCE_GROUPS, type SourceGroup } from './sourceGroups.ts'
import './SourcesPage.css'

/** Lists all used data sources with owner, license and link (US-502). */
export function SourcesPage() {
  const { t } = useTranslation()
  const title = t('sourcesPage.title')

  useEffect(() => {
    document.title = `${title} – MyHeatPlan`
  }, [title])

  return (
    <main className="sources-page">
      <Brand />
      <a href="/">{t('sourcesPage.back')}</a>
      <h1>{title}</h1>
      <p>{t('sourcesPage.introduction')}</p>
      {SOURCE_GROUPS.map((group) => (
        <SourceGroupSection key={group.id} group={group} />
      ))}
    </main>
  )
}

function SourceGroupSection({ group }: { readonly group: SourceGroup }) {
  const { t } = useTranslation()
  const headingId = useId()

  return (
    <section aria-labelledby={headingId}>
      <h2 id={headingId}>{t(`sourcesPage.group.${group.id}`)}</h2>
      <ul className="sources-page__list">
        {group.sources.map((source) => (
          <SourceEntry key={source.sourceId} source={source} />
        ))}
      </ul>
    </section>
  )
}

function SourceEntry({ source }: { readonly source: ListedSource }) {
  const { t } = useTranslation()
  const { content, owner = t('sourcesPage.baseMapOwner'), license, requiredCredit, datasetUrl } = source

  return (
    <li className="sources-page__entry">
      <h3>{t(`sourcesPage.content.${content}`)}</h3>
      <p>{owner}</p>
      {requiredCredit && requiredCredit !== owner && (
        <p>
          {t('sourcesPage.credit')} {requiredCredit}
        </p>
      )}
      <p>
        {t('sourcesPage.license')} <ExternalLink url={license.url}>{license.label}</ExternalLink>
        {datasetUrl && (
          <>
            {' · '}
            <ExternalLink url={datasetUrl}>{t('map.attribution.dataset')}</ExternalLink>
          </>
        )}
      </p>
    </li>
  )
}
