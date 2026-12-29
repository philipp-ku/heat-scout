import { Trans, useTranslation } from 'react-i18next'
import type { BuildingCheckLookupResponse, GroundSourceYield } from '../api/types.ts'
import { ExternalLink } from '../ExternalLink.tsx'
import { GEOTHERMAL_PERMIT_URL } from '../sources.ts'
import { Answer } from './Answer.tsx'
import { canBePermitted } from './geothermalPermission.ts'
import { LookupSection } from './LookupSection.tsx'
import type { Lookup } from './useLookup.ts'

interface GeothermalSectionProps {
  readonly lookup: Lookup<BuildingCheckLookupResponse>
}

/** Whether geothermal use can be permitted at a Berlin address and, if so, how much heat the ground gives. */
export function GeothermalSection({ lookup }: GeothermalSectionProps) {
  const { t } = useTranslation()

  return (
    <LookupSection title={t('geothermal.title')} icon="geothermal" failedText={t('geothermal.failed')} lookup={lookup}>
      {(response) => <GeothermalAnswer response={response} />}
    </LookupSection>
  )
}

function GeothermalAnswer({ response }: { readonly response: BuildingCheckLookupResponse }) {
  const { t } = useTranslation()
  const { permission, relation } = response.geothermalPermission ?? {}
  if (permission === undefined) {
    return <p className="result-panel__text">{t('geothermal.noInformation')}</p>
  }
  const nearestHint = relation === 'NEAREST' ? t('geothermal.nearestHint') : undefined
  if (permission === 'WATER') {
    return (
      <>
        <p className="result-panel__text">{t('geothermal.water')}</p>
        {nearestHint && <p className="result-panel__text">{nearestHint}</p>}
      </>
    )
  }
  const limits = [`${t(`geothermal.limits.${permission}`)} ${t('geothermal.authority')}`, nearestHint]
  if (!canBePermitted(permission)) {
    return <Answer answer={t('geothermal.notPermitted')} limits={limits} />
  }

  return (
    <Answer answer={t('geothermal.canBePermitted')} limits={limits}>
      <GroundYield groundYield={response.groundSourceYield} />
      <p>{t('geothermal.notAPermit')}</p>
      <p>
        <ExternalLink url={GEOTHERMAL_PERMIT_URL}>{t('geothermal.permitLink')}</ExternalLink>
      </p>
    </Answer>
  )
}

/** How much heat the ground gives per metre of borehole. It says nothing about the permission to drill. */
function GroundYield({ groundYield }: { readonly groundYield: GroundSourceYield | undefined }) {
  const { t } = useTranslation()
  const { yieldClass, relation } = groundYield ?? {}

  return (
    <>
      <h3>{t('groundYield.title')}</h3>
      {yieldClass === undefined ? (
        <p>{t('groundYield.noInformation')}</p>
      ) : (
        <>
          <p>
            <Trans
              i18nKey="groundYield.valueWithLimits"
              values={{ value: t(`groundYield.value.${yieldClass}`) }}
              components={{ strong: <strong /> }}
            />
          </p>
          {relation === 'NEAREST' && <p>{t('geothermal.nearestHint')}</p>}
          <p>{t('groundYield.meaning')}</p>
          <p>{t('groundYield.basis')}</p>
        </>
      )}
    </>
  )
}
