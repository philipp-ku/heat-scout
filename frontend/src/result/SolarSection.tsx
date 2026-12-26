import { Trans, useTranslation } from 'react-i18next'
import type { BuildingCheckLookupResponse, FoundAddress, SolarPotential } from '../api/types.ts'
import { formatNumber } from '../i18n/formatNumber.ts'
import { ExternalLink } from './ExternalLink.tsx'
import { LookupSection } from './LookupSection.tsx'
import { SourceNote } from './SourceNote.tsx'
import type { Lookup } from './useLookup.ts'

interface SolarSectionProps {
  /** STUB for #147: not used yet. */
  readonly city: FoundAddress['city']
  readonly lookup: Lookup<BuildingCheckLookupResponse>
}

/** Solar potential of the building at a Berlin address, as calculated by the city. */
export function SolarSection({ lookup }: SolarSectionProps) {
  const { t } = useTranslation()

  return (
    <LookupSection title={t('solar.title')} failedText={t('solar.failed')} lookup={lookup}>
      {(response) => <SolarAnswer potential={response.solarPotential} />}
    </LookupSection>
  )
}

function SolarAnswer({ potential }: { readonly potential: SolarPotential | undefined }) {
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
          <ExternalLink url={calculatorUrl}>{t('solar.calculatorLink')}</ExternalLink>
        </p>
      )}
      {source && <SourceNote source={source} />}
    </>
  )
}

function RoofCapacity({ potential }: { readonly potential: SolarPotential }) {
  const { t, i18n } = useTranslation()
  const { peakPowerKilowatts, suitableAreaSquareMetres } = potential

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
      {suitableAreaSquareMetres !== undefined && (
        <p className="result-panel__text">
          {t('solar.area', { area: formatNumber(suitableAreaSquareMetres, i18n.language) })}
        </p>
      )}
      <p className="result-panel__note">{t('solar.building')}</p>
    </>
  )
}
