import { useTranslation } from 'react-i18next'
import type { FoundAddress, HeatSupplyAreaLookupResponse } from '../api/types.ts'
import { AreaResult } from './AreaResult.tsx'
import { BuildingSection } from './BuildingSection.tsx'
import { GeothermalSection } from './GeothermalSection.tsx'
import { HeatingMixSection } from './HeatingMixSection.tsx'
import { heatNetworkOptionOf } from './heatNetworkOption.ts'
import { HeatPumpSection } from './HeatPumpSection.tsx'
import { LookupSection } from './LookupSection.tsx'
import './ResultPanel.css'
import { ResultSources } from './ResultSources.tsx'
import { ResultTabs } from './ResultTabs.tsx'
import type { ResultTopic } from './resultTopics.ts'
import { SolarSection } from './SolarSection.tsx'
import { useBuildingCheckLookup } from './useBuildingCheckLookup.ts'
import { useHeatSupplyLookup } from './useHeatSupplyLookup.ts'
import type { Lookup } from './useLookup.ts'

interface ResultPanelProps {
  readonly address: FoundAddress
  readonly topic: ResultTopic
  readonly onTopicChange: (topic: ResultTopic) => void
}

/** Results for an address in one tab per topic, each with the sources of its own facts of the building check. */
export function ResultPanel({ address, topic, onTopicChange }: ResultPanelProps) {
  const { t } = useTranslation()
  const heatSupply = useHeatSupplyLookup(address.location)
  const buildingCheck = useBuildingCheckLookup(address)

  return (
    <>
      <h1 className="visually-hidden">{t('result.heading', { address: address.formatted })}</h1>
      <ResultTabs
        selected={topic}
        onSelect={onTopicChange}
        panels={{
          heat: (
            <>
              <HeatSupplySection lookup={heatSupply} />
              {address.city === 'BERLIN' && (
                <>
                  <BuildingSection lookup={buildingCheck} heatNetwork={heatNetworkOptionOf(heatSupply.response)} />
                  <GeothermalSection lookup={buildingCheck} />
                </>
              )}
              {address.city === 'HAMBURG' && (
                <>
                  <HeatingMixSection lookup={buildingCheck} />
                  <HeatPumpSection lookup={buildingCheck} />
                </>
              )}
              <ResultSources lookup={buildingCheck} topic="heat" />
            </>
          ),
          photovoltaics: (
            <>
              <SolarSection city={address.city} lookup={buildingCheck} />
              <ResultSources lookup={buildingCheck} topic="photovoltaics" />
            </>
          ),
        }}
      />
    </>
  )
}

/** Heat supply result for an address: hints, the areas with their summaries, or a state text. */
function HeatSupplySection({ lookup }: { readonly lookup: Lookup<HeatSupplyAreaLookupResponse> }) {
  const { t } = useTranslation()

  return (
    <LookupSection title={t('result.title')} icon="heatSupply" failedText={t('result.failed')} lookup={lookup}>
      {(response) => <HeatSupplyAnswer response={response} />}
    </LookupSection>
  )
}

function HeatSupplyAnswer({ response }: { readonly response: HeatSupplyAreaLookupResponse }) {
  const { t } = useTranslation()
  if (response.result === 'NO_INFORMATION') {
    return <p className="result-panel__text">{t('result.noInformation')}</p>
  }
  const { areas } = response
  const isOnlyOwnArea = areas.length === 1 && areas[0].relation === 'CONTAINS'

  return (
    <>
      {response.result === 'NEAREST' && <p className="result-panel__text">{t('result.nearestHint')}</p>}
      {response.boundary && <p className="result-panel__text">{t('result.boundaryHint')}</p>}
      {areas.map((area) => (
        <AreaResult key={`${area.sourceId}-${area.areaKey}`} area={area} hidesRelation={isOnlyOwnArea} />
      ))}
    </>
  )
}
