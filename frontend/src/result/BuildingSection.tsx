import { useTranslation } from 'react-i18next'
import type { BuildingAge, BuildingCheckLookupResponse, BuildingType, FoundAddress } from '../api/types.ts'
import { Fact } from './Fact.tsx'
import { LookupSection } from './LookupSection.tsx'
import { SourceNotes } from './SourceNotes.tsx'
import { useBuildingCheckLookup } from './useBuildingCheckLookup.ts'

interface BuildingSectionProps {
  readonly address: FoundAddress
}

/** Predominant type and age of the buildings in the block of a Berlin address. */
export function BuildingSection({ address }: BuildingSectionProps) {
  const { t } = useTranslation()
  const lookup = useBuildingCheckLookup(address)

  return (
    <LookupSection title={t('building.title')} failedText={t('building.failed')} lookup={lookup}>
      {(response) => <BuildingAnswer response={response} />}
    </LookupSection>
  )
}

function BuildingAnswer({ response }: { readonly response: BuildingCheckLookupResponse }) {
  const { t } = useTranslation()
  const { buildingType, buildingAge } = response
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

/** Type and age come from different blocks of the source, so each value has its own hint. */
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
