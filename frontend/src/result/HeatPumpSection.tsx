import { Trans, useTranslation } from 'react-i18next'
import type { BuildingCheckLookupResponse, FactSource, FoundAddress, HeatPumpPotential } from '../api/types.ts'
import { LookupSection } from './LookupSection.tsx'
import { SourceNote } from './SourceNote.tsx'
import { useBuildingCheckLookup } from './useBuildingCheckLookup.ts'

interface HeatPumpSectionProps {
  readonly address: FoundAddress
}

/** Share of the buildings in the area of an address that heat pumps could theoretically heat. */
export function HeatPumpSection({ address }: HeatPumpSectionProps) {
  const { t } = useTranslation()
  const lookup = useBuildingCheckLookup(address)

  return (
    <LookupSection title={t('heatPump.title')} failedText={t('heatPump.failed')} lookup={lookup}>
      {(response) => <HeatPumpAnswer response={response} />}
    </LookupSection>
  )
}

function HeatPumpAnswer({ response }: { readonly response: BuildingCheckLookupResponse }) {
  const { t } = useTranslation()
  const { heatPumpGroundSource, heatPumpAirSource } = response
  const shown = [heatPumpGroundSource, heatPumpAirSource].filter(hasValue)

  return (
    <>
      {shown.some(({ relation }) => relation === 'NEAREST') && (
        <p className="result-panel__text">{t('heatPump.nearestHint')}</p>
      )}
      <HeatPumpType type="GROUND_SOURCE" potential={heatPumpGroundSource} />
      <HeatPumpType type="AIR_SOURCE" potential={heatPumpAirSource} />
      {shown.length > 0 && <p className="heat-pump__note">{t('heatPump.note')}</p>}
      {distinctSources(shown).map((source) => (
        <SourceNote key={sourceKey(source)} source={source} />
      ))}
    </>
  )
}

interface HeatPumpTypeProps {
  readonly type: 'GROUND_SOURCE' | 'AIR_SOURCE'
  readonly potential: HeatPumpPotential | undefined
}

function HeatPumpType({ type, potential }: HeatPumpTypeProps) {
  const { t } = useTranslation()
  const percent = potential?.buildingSharePercent

  return (
    <>
      <h3 className="heat-pump__type">{t(`heatPump.type.${type}`)}</h3>
      <p className="heat-pump__value">
        {percent === undefined ? (
          t('heatPump.noInformation')
        ) : (
          <Trans i18nKey="heatPump.value" values={{ percent }} components={{ strong: <strong /> }} />
        )}
        {/* Without this context, 100 % looks like a special quality of the address. */}
        {type === 'AIR_SOURCE' && percent === 100 && ` ${t('heatPump.usualInHamburg')}`}
      </p>
    </>
  )
}

function hasValue(potential: HeatPumpPotential | undefined): potential is HeatPumpPotential {
  return potential?.buildingSharePercent !== undefined
}

function distinctSources(potentials: readonly HeatPumpPotential[]): FactSource[] {
  const sources = potentials.flatMap(({ source }) => source ?? [])
  return [...new Map(sources.map((source) => [sourceKey(source), source])).values()]
}

function sourceKey({ sourceId, dataDate }: FactSource): string {
  return `${sourceId} ${dataDate}`
}
