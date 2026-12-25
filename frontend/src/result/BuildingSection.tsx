import { useTranslation } from 'react-i18next'
import type { BuildingAge, BuildingCheckLookupResponse, BuildingType } from '../api/types.ts'
import { Fact } from './Fact.tsx'
import type { HeatNetworkOption } from './heatNetworkOption.ts'
import { HeatPumpHint } from './HeatPumpHint.tsx'
import { LookupSection } from './LookupSection.tsx'
import { SourceNotes } from './SourceNotes.tsx'
import type { Lookup } from './useLookup.ts'

interface BuildingSectionProps {
  readonly lookup: Lookup<BuildingCheckLookupResponse>
  readonly heatNetwork: HeatNetworkOption | undefined
}

/** Type and age of the buildings in the block of a Berlin address and the heat pump hint based on them. */
export function BuildingSection({ lookup, heatNetwork }: BuildingSectionProps) {
  const { t } = useTranslation()

  return (
    <LookupSection title={t('building.title')} failedText={t('building.failed')} lookup={lookup}>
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
  const { buildingType, buildingAge, heatPumpHint } = response
  const category = buildingType?.category
  const ageClass = buildingAge?.ageClass
  const shown = [category && buildingType, ageClass && buildingAge].filter((fact) => fact !== undefined)

  return (
    <>
      <BlockFact
        title={t('building.typeTitle')}
        value={category && t(`building.type.${category}`)}
        relation={buildingType?.relation}
      />
      <BlockFact
        title={t('building.ageTitle')}
        value={ageClass && t(`building.age.${ageClass}`)}
        relation={buildingAge?.relation}
      />
      {heatPumpHint && <HeatPumpHint hint={heatPumpHint} heatNetwork={heatNetwork} />}
      {shown.length > 0 && <p className="result-panel__note">{t('building.note')}</p>}
      <SourceNotes sources={shown.flatMap(({ source }) => source ?? [])} />
    </>
  )
}

interface BlockFactProps {
  readonly title: string
  readonly value: string | undefined
  readonly relation: (BuildingType | BuildingAge)['relation']
}

/** The two layers of the source cover different blocks, so each value has its own hint. */
function BlockFact({ title, value, relation }: BlockFactProps) {
  const { t } = useTranslation()

  return (
    <>
      <Fact title={title}>{value ?? t('building.noInformation')}</Fact>
      {value !== undefined && relation === 'NEAREST' && (
        <p className="result-panel__text">{t('building.nearestHint')}</p>
      )}
    </>
  )
}
