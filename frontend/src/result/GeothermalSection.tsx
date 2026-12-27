import { Trans, useTranslation } from 'react-i18next'
import type { BuildingCheckLookupResponse } from '../api/types.ts'
import { GEOTHERMAL_PERMIT_URL } from '../sources.ts'
import { ExternalLink } from '../ExternalLink.tsx'
import { GroundYield } from './GroundYield.tsx'
import { LookupSection } from './LookupSection.tsx'
import { SourceNote } from './SourceNote.tsx'
import type { Lookup } from './useLookup.ts'

interface GeothermalSectionProps {
  readonly lookup: Lookup<BuildingCheckLookupResponse>
}

/** Whether geothermal use can be permitted at a Berlin address and, if so, how much heat the ground gives. */
export function GeothermalSection({ lookup }: GeothermalSectionProps) {
  const { t } = useTranslation()

  return (
    <LookupSection title={t('geothermal.title')} failedText={t('geothermal.failed')} lookup={lookup}>
      {(response) => <GeothermalAnswer response={response} />}
    </LookupSection>
  )
}

function GeothermalAnswer({ response }: { readonly response: BuildingCheckLookupResponse }) {
  const { t } = useTranslation()
  const { permission, relation, source } = response.geothermalPermission ?? {}
  if (permission === undefined) {
    return <p className="result-panel__text">{t('geothermal.noInformation')}</p>
  }
  const isWater = permission === 'WATER'
  const canBePermitted = !isWater && permission !== 'NOT_PERMITTED'

  return (
    <>
      <p className="result-panel__text">
        <Trans i18nKey={`geothermal.permission.${permission}`} components={{ strong: <strong /> }} />
      </p>
      {relation === 'NEAREST' && <p className="result-panel__text">{t('geothermal.nearestHint')}</p>}
      {!isWater && <p className="result-panel__note">{t('geothermal.note')}</p>}
      {canBePermitted && (
        <p className="result-panel__note">
          <ExternalLink url={GEOTHERMAL_PERMIT_URL}>{t('geothermal.permitLink')}</ExternalLink>
        </p>
      )}
      {source && <SourceNote source={source} />}
      {canBePermitted && <GroundYield groundYield={response.groundSourceYield} />}
    </>
  )
}
