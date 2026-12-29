import { useTranslation } from 'react-i18next'
import type { BuildingCheckLookupResponse } from '../api/types.ts'
import { Answer } from './Answer.tsx'
import { LookupSection } from './LookupSection.tsx'
import type { Lookup } from './useLookup.ts'

interface HeatPumpSectionProps {
  readonly lookup: Lookup<BuildingCheckLookupResponse>
}

/** Share of the buildings in the area of a Hamburg address that heat pumps could theoretically heat. */
export function HeatPumpSection({ lookup }: HeatPumpSectionProps) {
  const { t } = useTranslation()

  return (
    <LookupSection title={t('heatPump.title')} icon="heatPump" failedText={t('heatPump.failed')} lookup={lookup}>
      {(response) => <HeatPumpAnswer response={response} />}
    </LookupSection>
  )
}

function HeatPumpAnswer({ response }: { readonly response: BuildingCheckLookupResponse }) {
  const { t } = useTranslation()
  const { heatPumpAirSource, heatPumpGroundSource } = response
  const airPercent = heatPumpAirSource?.buildingSharePercent
  const groundPercent = heatPumpGroundSource?.buildingSharePercent
  if (airPercent === undefined && groundPercent === undefined) {
    return <p className="result-panel__text">{t('heatPump.noInformation')}</p>
  }
  // A potential without information has no relation.
  const isNearest = [heatPumpAirSource, heatPumpGroundSource].some((potential) => potential?.relation === 'NEAREST')

  return (
    <Answer
      answer={[
        airPercent === undefined ? t('heatPump.noAirSource') : t('heatPump.airSource', { percent: airPercent }),
        groundPercent === undefined
          ? t('heatPump.noGroundSource')
          : t('heatPump.groundSource', { percent: groundPercent }),
      ]}
      limits={[t('heatPump.limits'), isNearest ? t('heatPump.nearestHint') : undefined]}
    >
      {/* Without this context, 100 % looks like a special quality of the address. */}
      {airPercent === 100 && <p>{t('heatPump.usualInHamburg')}</p>}
      <p>{t('heatPump.note')}</p>
    </Answer>
  )
}
