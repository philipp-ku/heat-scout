import { useId } from 'react'
import { useTranslation } from 'react-i18next'
import type { LookedUpArea } from '../api/types.ts'
import { AreaSummary } from './AreaSummary.tsx'

interface AreaResultProps {
  readonly area: LookedUpArea
  /** Leaves out the visible relation; screen readers still get it as the name of the area. */
  readonly hidesRelation: boolean
}

/** One area of a lookup result: its relation to the address and the summary of its heat supply. */
export function AreaResult({ area, hidesRelation }: AreaResultProps) {
  const { t } = useTranslation()
  const labelId = useId()
  const relation = t(`result.relation.${area.relation}`)
  if (hidesRelation) {
    return (
      <article aria-label={relation}>
        <AreaSummary area={area} />
      </article>
    )
  }

  return (
    <article className="area-result" aria-labelledby={labelId}>
      <h3 id={labelId} className="area-result__label">
        {relation}
      </h3>
      <AreaSummary area={area} />
    </article>
  )
}
