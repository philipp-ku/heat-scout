import { useId } from 'react'
import { useTranslation } from 'react-i18next'
import type { LookedUpArea } from '../api/types.ts'
import { AreaSummary } from './AreaSummary.tsx'

interface AreaResultProps {
  readonly area: LookedUpArea
}

/** One area of a lookup result: its relation to the address and the summary of its heat supply. */
export function AreaResult({ area }: AreaResultProps) {
  const { t } = useTranslation()
  const labelId = useId()

  return (
    <article className="area-result" aria-labelledby={labelId}>
      <h3 id={labelId} className="area-result__label">
        {t(`result.relation.${area.relation}`)}
      </h3>
      <AreaSummary area={area} />
    </article>
  )
}
