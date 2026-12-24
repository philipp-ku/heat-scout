import { useTranslation } from 'react-i18next'
import type { LookedUpArea } from '../api/types.ts'
import type { TextKey, TextPart } from './statementText.ts'
import { summaryOf } from './summary.ts'

interface AreaSummaryProps {
  readonly area: LookedUpArea
}

/** The summary of an area: the latest state, the earlier states if it changed, and the notes. */
export function AreaSummary({ area }: AreaSummaryProps) {
  const { t } = useTranslation()
  const { lead, earlier, notes } = summaryOf(area)

  return (
    <>
      <p className="area-summary__lead">{translateAll(t, lead).join(' ')}</p>
      {earlier.length > 0 && (
        <ol className="area-summary__earlier">
          {earlier.map(({ label, texts }) => (
            <li key={label.params?.year}>
              {translate(t, label)} {translateAll(t, texts).join(', ')}
            </li>
          ))}
        </ol>
      )}
      {notes.length > 0 && <p className="area-summary__notes">{translateAll(t, notes).join(' ')}</p>}
    </>
  )
}

type Translate = ReturnType<typeof useTranslation>['t']

function translateAll(t: Translate, parts: readonly TextPart[]): string[] {
  return parts.map((part) => translate(t, part))
}

// The keys are checked against the catalog when the parts are built. i18next cannot match a union
// of keys to their individual parameters, so the call is widened once here.
function translate(t: Translate, part: TextPart): string {
  return (t as unknown as (key: TextKey, params?: TextPart['params']) => string)(part.key, part.params)
}
