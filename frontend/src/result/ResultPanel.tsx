import { useTranslation } from 'react-i18next'
import type { FoundAddress, GeoJsonPoint, HeatSupplyAreaLookupResponse } from '../api/types.ts'
import { AreaResult } from './AreaResult.tsx'
import { BuildingSection } from './BuildingSection.tsx'
import { HeatPumpSection } from './HeatPumpSection.tsx'
import { LookupSection } from './LookupSection.tsx'
import './ResultPanel.css'
import { useHeatSupplyLookup } from './useHeatSupplyLookup.ts'

interface ResultPanelProps {
  readonly address: FoundAddress
}

/** Results for an address: the heat supply, then the buildings (Berlin) or the potential of heat pumps (Hamburg). */
export function ResultPanel({ address }: ResultPanelProps) {
  return (
    <div className="result-panel">
      <HeatSupplySection location={address.location} />
      {address.city === 'BERLIN' && <BuildingSection address={address} />}
      {address.city === 'HAMBURG' && <HeatPumpSection address={address} />}
    </div>
  )
}

/** Heat supply result for a location: hints, the areas with their summaries, or a state text. */
function HeatSupplySection({ location }: { readonly location: GeoJsonPoint }) {
  const { t } = useTranslation()
  const lookup = useHeatSupplyLookup(location)

  return (
    <LookupSection title={t('result.title')} failedText={t('result.failed')} lookup={lookup}>
      {(response) => <HeatSupplyAnswer response={response} />}
    </LookupSection>
  )
}

function HeatSupplyAnswer({ response }: { readonly response: HeatSupplyAreaLookupResponse }) {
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
