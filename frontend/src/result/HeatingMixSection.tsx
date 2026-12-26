import { useTranslation } from 'react-i18next'
import type { BuildingCheckLookupResponse, HeatingMix } from '../api/types.ts'
import { LookupSection } from './LookupSection.tsx'
import { SourceNote } from './SourceNote.tsx'
import type { Lookup } from './useLookup.ts'

// Known types in the order for equal shares.
const KNOWN_HEATING_TYPES = ['heatNetwork', 'fossil', 'electric', 'biogenic'] as const

type HeatingType = (typeof KNOWN_HEATING_TYPES)[number] | 'unknown'

interface HeatingShare {
  readonly type: HeatingType
  readonly percent: number
}

interface HeatingMixSectionProps {
  readonly lookup: Lookup<BuildingCheckLookupResponse>
}

/** How the buildings in the area of a Hamburg address are heated, mostly as of 2022 (US-304). */
export function HeatingMixSection({ lookup }: HeatingMixSectionProps) {
  const { t } = useTranslation()

  return (
    <LookupSection title={t('heatingMix.title')} failedText={t('heatingMix.failed')} lookup={lookup}>
      {(response) => <HeatingMixAnswer mix={response.heatingMix} />}
    </LookupSection>
  )
}

function HeatingMixAnswer({ mix }: { readonly mix: HeatingMix | undefined }) {
  const { t } = useTranslation()
  if (mix?.status !== 'AVAILABLE') {
    return <p className="result-panel__text">{t('heatingMix.noInformation')}</p>
  }
  const { relation, unknownPercent, source } = mix

  return (
    <>
      {relation === 'NEAREST' && <p className="result-panel__text">{t('heatingMix.nearestHint')}</p>}
      {unknownPercent === 100 ? (
        <p className="result-panel__text">{t('heatingMix.allUnknown')}</p>
      ) : (
        <HeatingShares shares={shownSharesOf(mix)} />
      )}
      {source && <SourceNote source={source} />}
    </>
  )
}

function HeatingShares({ shares }: { readonly shares: readonly HeatingShare[] }) {
  const { t } = useTranslation()

  return (
    <>
      <p className="result-panel__text">{t('heatingMix.introduction')}</p>
      <ul className="heating-mix">
        {shares.map(({ type, percent }) => (
          <li key={type} className="heating-mix__row">
            <span className="heating-mix__name">{t(`heatingMix.type.${type}`)}</span>
            <strong>{t('heatingMix.share', { percent })}</strong>
            <span className="heating-mix__bar" aria-hidden="true">
              <span className="heating-mix__fill" style={{ width: `${percent}%` }} />
            </span>
          </li>
        ))}
      </ul>
      <p className="result-panel__note">{t('heatingMix.note')}</p>
    </>
  )
}

/** The types that occur in the area: the largest share first, "unknown" always last. */
function shownSharesOf(mix: HeatingMix): HeatingShare[] {
  const known = KNOWN_HEATING_TYPES.map((type) => shareOf(mix, type)).sort((a, b) => b.percent - a.percent)
  return [...known, shareOf(mix, 'unknown')].filter(({ percent }) => percent > 0)
}

function shareOf(mix: HeatingMix, type: HeatingType): HeatingShare {
  return { type, percent: mix[`${type}Percent`] ?? 0 }
}
