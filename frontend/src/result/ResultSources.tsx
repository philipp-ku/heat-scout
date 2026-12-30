import { useId } from 'react'
import { useTranslation } from 'react-i18next'
import type { BuildingCheckLookupResponse } from '../api/types.ts'
import type { ResultTopic } from './resultTopics.ts'
import { shownSourcesOf, sourceKeyOf } from './shownSources.ts'
import { SourceNote } from './SourceNote.tsx'
import type { Lookup } from './useLookup.ts'

interface ResultSourcesProps {
  readonly lookup: Lookup<BuildingCheckLookupResponse>
  readonly topic: ResultTopic
}

/**
 * The sources of the facts that the tab of a topic shows. They are never in a part that opens,
 * because licenses require the credits.
 */
export function ResultSources({ lookup, topic }: ResultSourcesProps) {
  const { t } = useTranslation()
  const headingId = useId()
  const sources = lookup.response ? shownSourcesOf(lookup.response, topic) : []
  if (sources.length === 0) {
    return null
  }

  return (
    <section aria-labelledby={headingId}>
      <h2 id={headingId} className="result-sources__title">
        {t('source.title')}
      </h2>
      {sources.map((shown) => (
        <SourceNote key={sourceKeyOf(shown)} topic={shown.topic} source={shown.source} />
      ))}
    </section>
  )
}
