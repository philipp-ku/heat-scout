import type { TFunction } from 'i18next'
import { useTranslation } from 'react-i18next'
import type { BuildingCheckLookupResponse, FoundAddress, SolarPotential, YearlySolarYield } from '../api/types.ts'
import { ExternalLink } from '../ExternalLink.tsx'
import { formatNumber } from '../i18n/formatNumber.ts'
import { Answer } from './Answer.tsx'
import { LookupSection } from './LookupSection.tsx'
import { hasKnownDirections, knownRatingOf } from './roofSideCodes.ts'
import { RoofSides } from './RoofSides.tsx'
import type { Lookup } from './useLookup.ts'

interface SolarSectionProps {
  readonly city: FoundAddress['city']
  readonly lookup: Lookup<BuildingCheckLookupResponse>
}

/** Solar potential of the building at the address, as calculated by the city. */
export function SolarSection({ city, lookup }: SolarSectionProps) {
  const { t } = useTranslation()

  return (
    <LookupSection title={t('solar.title')} icon="solar" failedText={t('solar.failed')} lookup={lookup}>
      {(response) => <SolarAnswer city={city} potential={response.solarPotential} />}
    </LookupSection>
  )
}

interface SolarAnswerProps {
  readonly city: FoundAddress['city']
  readonly potential: SolarPotential | undefined
}

function SolarAnswer({ city, potential }: SolarAnswerProps) {
  const { t } = useTranslation()
  if (potential?.status !== 'AVAILABLE') {
    return <p className="result-panel__text">{t('solar.noInformation')}</p>
  }
  if (potential.suitableRoof) {
    return <RoofCapacity city={city} potential={potential} />
  }
  return (
    <>
      <p className="result-panel__text">{t('solar.noSuitableRoof')}</p>
      {potential.monument && <p className="result-panel__text">{t('solar.monument')}</p>}
      <p className="result-panel__text">{t('solar.estimate')}</p>
    </>
  )
}

interface RoofCapacityProps {
  readonly city: FoundAddress['city']
  readonly potential: SolarPotential
}

function RoofCapacity({ city, potential }: RoofCapacityProps) {
  const { t, i18n } = useTranslation()
  const { peakPowerKilowatts: power, suitableAreaSquareMetres: area, monument, note, calculatorUrl } = potential
  const { yearlyYield, roofSides } = potential
  const showsRating =
    roofSides !== undefined &&
    hasKnownDirections(roofSides, i18n) &&
    roofSides.some((group) => knownRatingOf(group, i18n) !== undefined)

  return (
    <>
      <Answer
        answer={
          power === undefined
            ? t('solar.suitableRoof')
            : t('solar.power', { power: formatNumber(power, i18n.language, 1) })
        }
        limits={[
          yearlyYield && yearlyYieldText(yearlyYield, t, i18n.language),
          area === undefined
            ? t('solar.wholeBuilding')
            : t('solar.area', { area: formatNumber(area, i18n.language) }),
          monument ? t('solar.monument') : undefined,
        ]}
      >
        <p>{t('solar.powerUnit')}</p>
        {/* A newer backend may send a code without a text. */}
        {note && i18n.exists(`solar.note.${note}`) && <p>{t(`solar.note.${note}`)}</p>}
        {yearlyYield && <p>{t('solar.yearlyYield.explanation')}</p>}
        {showsRating && <p>{t('solar.roofSides.ratingExplanation')}</p>}
        <p>{t('solar.building')}</p>
        {calculatorUrl && (
          <p>
            <ExternalLink url={calculatorUrl}>{t(`solar.calculatorLink.${city}`)}</ExternalLink>
          </p>
        )}
      </Answer>
      {roofSides && <RoofSides groups={roofSides} />}
    </>
  )
}

function yearlyYieldText(
  { fromKilowattHours: from, toKilowattHours: to }: YearlySolarYield,
  t: TFunction,
  language: string,
): string {
  return from === to
    ? t('solar.yearlyYield.single', { value: formatNumber(from, language) })
    : t('solar.yearlyYield.range', { from: formatNumber(from, language), to: formatNumber(to, language) })
}
