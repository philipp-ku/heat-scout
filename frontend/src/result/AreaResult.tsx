import { useId } from 'react'
import { useTranslation } from 'react-i18next'
import type { LookedUpArea, SupplyStatement } from '../api/types.ts'
import { categoryKey } from './statementText.ts'
import { Timeline } from './Timeline.tsx'

interface AreaResultProps {
  readonly area: LookedUpArea
}

/** One area of a lookup result: its relation to the address, the latest category and the timeline. */
export function AreaResult({ area }: AreaResultProps) {
  const { t } = useTranslation()
  const labelId = useId()
  const latest = latestStatement(area.statements)

  return (
    <article className="area-result" aria-labelledby={labelId}>
      <h3 id={labelId} className="area-result__label">
        {t(`result.relation.${area.relation}`)}
      </h3>
      {latest && (
        <p className="area-result__headline">
          {t('result.headline', { year: latest.referenceYear, category: t(categoryKey(latest.category)) })}
        </p>
      )}
      <Timeline area={area} />
    </article>
  )
}

function latestStatement(statements: readonly SupplyStatement[]): SupplyStatement | undefined {
  return statements.reduce<SupplyStatement | undefined>(
    (latest, statement) => (latest && latest.referenceYear >= statement.referenceYear ? latest : statement),
    undefined,
  )
}
