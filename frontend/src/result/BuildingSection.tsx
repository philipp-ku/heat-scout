import { useTranslation } from 'react-i18next'
import type { BuildingCheckLookupResponse } from '../api/types.ts'
import { Answer } from './Answer.tsx'
import type { HeatNetworkOption } from './heatNetworkOption.ts'
import { LookupSection } from './LookupSection.tsx'
import type { Lookup } from './useLookup.ts'

interface BuildingSectionProps {
  readonly lookup: Lookup<BuildingCheckLookupResponse>
  readonly heatNetwork: HeatNetworkOption | undefined
}

/** Assessment for a heat pump at a Berlin address, derived from type and age of the buildings in its block. */
export function BuildingSection({ lookup, heatNetwork }: BuildingSectionProps) {
  const { t } = useTranslation()

  return (
    <LookupSection title={t('heatPump.title')} icon="heatPump" failedText={t('heatPump.failed')} lookup={lookup}>
      {(response) => <BuildingAnswer response={response} heatNetwork={heatNetwork} />}
    </LookupSection>
  )
}

interface BuildingAnswerProps {
  readonly response: BuildingCheckLookupResponse
  readonly heatNetwork: HeatNetworkOption | undefined
}

function BuildingAnswer({ response, heatNetwork }: BuildingAnswerProps) {
  const { t } = useTranslation()
  const blockTexts = useBlockTexts(response)
  const { level, reason } = response.heatPumpHint ?? {}
  const reasonText = reason && t(`heatPumpHint.reason.${reason}`)
  if (level === undefined) {
    const limits = [...blockTexts, reasonText && `${reasonText} ${t('heatPumpHint.notUnsuitable')}`]
    return <Answer answer={t('heatPumpHint.noLevel')} limits={limits} />
  }

  return (
    <Answer answer={t(`heatPumpHint.level.${level}`)} limits={blockTexts}>
      <p>{reasonText}</p>
      {heatNetwork && <p>{t(`heatPumpHint.heatNetwork.${heatNetwork}`)}</p>}
      <p>{t('heatPumpHint.ownRules')}</p>
    </Answer>
  )
}

/** Type and age of the buildings in the block, and whether they are those of the nearest block. */
function useBlockTexts({ buildingType, buildingAge }: BuildingCheckLookupResponse): (string | undefined)[] {
  const { t } = useTranslation()
  const category = buildingType?.category
  const ageClass = buildingAge?.ageClass
  if (category === undefined && ageClass === undefined) {
    return []
  }
  const type = category ? t(`building.type.${category}`) : t('building.noType')
  const age = ageClass ? t(`building.age.${ageClass}`) : t('building.noAge')
  const nearest = nearestValuesOf(category && buildingType?.relation, ageClass && buildingAge?.relation)
  return [t('building.block', { type, age }), nearest && t(`building.nearestHint.${nearest}`)]
}

type Relation = 'CONTAINS' | 'NEAREST'

/** The two layers of the source cover different blocks, so only one of the values may be of the nearest block. */
function nearestValuesOf(type: Relation | undefined, age: Relation | undefined): 'all' | 'type' | 'age' | undefined {
  if (type !== 'NEAREST' && age !== 'NEAREST') {
    return undefined
  }
  if (type === 'CONTAINS') {
    return 'age'
  }
  return age === 'CONTAINS' ? 'type' : 'all'
}
