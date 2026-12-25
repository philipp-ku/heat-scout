import { useTranslation } from 'react-i18next'
import type { HeatPumpHint as Hint } from '../api/types.ts'
import { Fact } from './Fact.tsx'
import type { HeatNetworkOption } from './heatNetworkOption.ts'

interface HeatPumpHintProps {
  readonly hint: Hint
  readonly heatNetwork: HeatNetworkOption | undefined
}

/** Assessment for a heat pump derived from type and age of the buildings, or why there is none. */
export function HeatPumpHint({ hint: { level, reason }, heatNetwork }: HeatPumpHintProps) {
  const { t } = useTranslation()
  const reasonText = t(`heatPumpHint.reason.${reason}`)

  return (
    <>
      <Fact title={t('heatPumpHint.title')}>
        <strong>{level ? t(`heatPumpHint.level.${level}`) : t('heatPumpHint.noLevel')}</strong>
      </Fact>
      <p className="result-panel__text">
        {level ? reasonText : `${reasonText} ${t('heatPumpHint.notUnsuitable')}`}
      </p>
      {level && heatNetwork && <p className="result-panel__text">{t(`heatPumpHint.heatNetwork.${heatNetwork}`)}</p>}
      {level && <p className="result-panel__note">{t('heatPumpHint.orientation')}</p>}
    </>
  )
}
