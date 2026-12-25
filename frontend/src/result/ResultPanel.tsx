import { useTranslation } from 'react-i18next'
import type { FoundAddress, GeoJsonPoint, HeatSupplyAreaLookupResponse } from '../api/types.ts'
import { AreaResult } from './AreaResult.tsx'
import { BuildingSection } from './BuildingSection.tsx'
import { GeothermalSection } from './GeothermalSection.tsx'
import { HeatPumpSection } from './HeatPumpSection.tsx'
import { LookupSection } from './LookupSection.tsx'
import './ResultPanel.css'
import { useBuildingCheckLookup } from './useBuildingCheckLookup.ts'
import { useHeatSupplyLookup } from './useHeatSupplyLookup.ts'

interface ResultPanelProps {
  readonly address: FoundAddress
}

/** Results for an address: the heat supply, then the facts of the building check for its city. */
export function ResultPanel({ address }: ResultPanelProps) {
  const buildingCheck = useBuildingCheckLookup(address)

  return (
    <div className="result-panel">
      <HeatSupplySection location={address.location} />
      {address.city === 'BERLIN' && (
        <>
          {/* STUB for the tests of #109: the heat network is not passed yet. */}
          <BuildingSection lookup={buildingCheck} heatNetwork={undefined} />
          <GeothermalSection lookup={buildingCheck} />
        </>
      )}
      {address.city === 'HAMBURG' && <HeatPumpSection lookup={buildingCheck} />}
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
