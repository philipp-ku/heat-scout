import { useId } from 'react'
import { useTranslation } from 'react-i18next'
import type { GeoJsonPoint, HeatSupplyAreaLookupResponse } from '../api/types.ts'
import { AreaResult } from './AreaResult.tsx'
import './ResultPanel.css'
import { type HeatSupplyLookup, useHeatSupplyLookup } from './useHeatSupplyLookup.ts'

interface ResultPanelProps {
  readonly location: GeoJsonPoint
}

/** Heat supply result for a location: hints, the areas with their summaries, or a state text. */
export function ResultPanel({ location }: ResultPanelProps) {
  const { t } = useTranslation()
  const headingId = useId()
  const lookup = useHeatSupplyLookup(location)

  return (
    <section className="result-panel" aria-labelledby={headingId}>
      <h2 id={headingId} className="result-panel__title">
        {t('result.title')}
      </h2>
      <div aria-live="polite">
        <ResultContent lookup={lookup} />
      </div>
    </section>
  )
}

function ResultContent({ lookup }: { readonly lookup: HeatSupplyLookup }) {
  const { t } = useTranslation()
  if (lookup.status === 'answer' && lookup.response) {
    return <LookupAnswer response={lookup.response} />
  }
  return <p className="result-panel__text">{t(lookup.status === 'failed' ? 'result.failed' : 'result.loading')}</p>
}

function LookupAnswer({ response }: { readonly response: HeatSupplyAreaLookupResponse }) {
  const { t } = useTranslation()
  if (response.result === 'NO_INFORMATION') {
    return <p className="result-panel__text">{t('result.noInformation')}</p>
  }
  return (
    <>
      {response.result === 'NEAREST' && <p className="result-panel__text">{t('result.nearestHint')}</p>}
      {response.boundary && <p className="result-panel__text">{t('result.boundaryHint')}</p>}
      {response.areas.map((area) => (
        <AreaResult key={`${area.sourceId}-${area.areaKey}`} area={area} />
      ))}
    </>
  )
}
