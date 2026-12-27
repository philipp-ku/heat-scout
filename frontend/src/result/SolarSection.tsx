import { Trans, useTranslation } from 'react-i18next'
import type { BuildingCheckLookupResponse, FoundAddress, SolarPotential } from '../api/types.ts'
import { formatNumber } from '../i18n/formatNumber.ts'
import { ExternalLink } from '../ExternalLink.tsx'
import { LookupSection } from './LookupSection.tsx'
import { SolarNote } from './SolarNote.tsx'
import { SourceNote } from './SourceNote.tsx'
import type { Lookup } from './useLookup.ts'

interface SolarSectionProps {
  readonly city: FoundAddress['city']
  readonly lookup: Lookup<BuildingCheckLookupResponse>
}

/** Solar potential of the building at the address, as calculated by the city. */
export function SolarSection({ city, lookup }: SolarSectionProps) {
  const { t } = useTranslation()

  return (
    <LookupSection title={t('solar.title')} failedText={t('solar.failed')} lookup={lookup}>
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
  const { suitableRoof, monument, calculatorUrl, source } = potential

  return (
    <>
      {suitableRoof ? (
        <RoofCapacity potential={potential} />
      ) : (
        <p className="result-panel__text">{t('solar.noSuitableRoof')}</p>
      )}
      {monument && <p className="result-panel__text">{t('solar.monument')}</p>}
      <p className="result-panel__note">{t('solar.estimate')}</p>
      {suitableRoof && calculatorUrl && (
        <p className="result-panel__note">
          <ExternalLink url={calculatorUrl}>{t(`solar.calculatorLink.${city}`)}</ExternalLink>
        </p>
      )}
      {source && <SourceNote source={source} />}
    </>
  )
}

function RoofCapacity({ potential }: { readonly potential: SolarPotential }) {
  const { t, i18n } = useTranslation()
  const { peakPowerKilowatts, suitableAreaSquareMetres, note } = potential

  return (
    <>
      {peakPowerKilowatts !== undefined && (
        <p className="result-panel__text">
          <Trans
            i18nKey="solar.power"
            values={{ power: formatNumber(peakPowerKilowatts, i18n.language, 1) }}
            components={{ strong: <strong /> }}
          />
        </p>
      )}
      <p className="result-panel__text">
        {suitableAreaSquareMetres !== undefined &&
          `${t('solar.area', { area: formatNumber(suitableAreaSquareMetres, i18n.language) })} `}
        {t('solar.powerUnit')}
      </p>
      {note && <SolarNote note={note} />}
      <p className="result-panel__note">{t('solar.building')}</p>
    </>
  )
}
