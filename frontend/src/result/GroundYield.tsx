import { useTranslation } from 'react-i18next'
import type { GroundSourceYield } from '../api/types.ts'
import { Fact } from './Fact.tsx'
import { SourceNote } from './SourceNote.tsx'

interface GroundYieldProps {
  readonly groundYield: GroundSourceYield | undefined
}

/** How much heat the ground gives per metre of borehole. It says nothing about the permission to drill. */
export function GroundYield({ groundYield }: GroundYieldProps) {
  const { t } = useTranslation()
  const { yieldClass, relation, source } = groundYield ?? {}
  if (yieldClass === undefined) {
    return <Fact title={t('groundYield.title')}>{t('groundYield.noInformation')}</Fact>
  }

  return (
    <>
      <Fact title={t('groundYield.title')}>
        <strong>{t(`groundYield.value.${yieldClass}`)}</strong>
      </Fact>
      {relation === 'NEAREST' && <p className="result-panel__text">{t('geothermal.nearestHint')}</p>}
      <p className="result-panel__text">{t('groundYield.meaning')}</p>
      <p className="result-panel__note">{t('groundYield.basis')}</p>
      <p className="result-panel__note">{t('groundYield.orientation')}</p>
      {source && <SourceNote source={source} />}
    </>
  )
}
