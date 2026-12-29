import { useTranslation } from 'react-i18next'
import type { BuildingCheckLookupResponse, HeatingMix } from '../api/types.ts'
import { Answer } from './Answer.tsx'
import { LookupSection } from './LookupSection.tsx'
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
    <LookupSection title={t('heatingMix.title')} icon="heatingToday" failedText={t('heatingMix.failed')} lookup={lookup}>
      {(response) => <HeatingMixAnswer mix={response.heatingMix} />}
    </LookupSection>
  )
}

function HeatingMixAnswer({ mix }: { readonly mix: HeatingMix | undefined }) {
  const { t } = useTranslation()
  if (mix?.status !== 'AVAILABLE') {
    return <p className="result-panel__text">{t('heatingMix.noInformation')}</p>
  }
  const nearestHint = mix.relation === 'NEAREST' ? t('heatingMix.nearestHint') : undefined
  const shares = shownSharesOf(mix)
  const [largest] = shares
  if (largest === undefined || largest.type === 'unknown') {
    return (
      <>
        {nearestHint && <p className="result-panel__text">{nearestHint}</p>}
        <p className="result-panel__text">{t('heatingMix.allUnknown')}</p>
      </>
    )
  }
  const { percent: unknownPercent } = shareOf(mix, 'unknown')
  const unknownText =
    unknownPercent > largest.percent ? t('heatingMix.unknownShare', { percent: unknownPercent }) : undefined

  return (
    <Answer
      answer={`${t('heatingMix.share', { percent: largest.percent })} ${t(`heatingMix.type.${largest.type}`)}`}
      limits={[t('heatingMix.limits'), unknownText, nearestHint]}
    >
      <HeatingShares shares={shares} />
      <p>{t('heatingMix.note')}</p>
    </Answer>
  )
}

function HeatingShares({ shares }: { readonly shares: readonly HeatingShare[] }) {
  const { t } = useTranslation()

  return (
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
  )
}

/** The types that occur in the area: the largest known share first, "unknown" always last. */
function shownSharesOf(mix: HeatingMix): HeatingShare[] {
  const known = KNOWN_HEATING_TYPES.map((type) => shareOf(mix, type)).sort((a, b) => b.percent - a.percent)
  return [...known, shareOf(mix, 'unknown')].filter(({ percent }) => percent > 0)
}

function shareOf(mix: HeatingMix, type: HeatingType): HeatingShare {
  return { type, percent: mix[`${type}Percent`] ?? 0 }
}
