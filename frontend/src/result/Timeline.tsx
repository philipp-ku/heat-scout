import { useTranslation } from 'react-i18next'
import type { LookedUpArea } from '../api/types.ts'
import { describeStatement, type TextKey, type TextPart } from './statementText.ts'
import { type TimelineRow, timelineOf, uncoveredNote } from './timeline.ts'

const NO_STATEMENT: readonly TextPart[] = [{ key: 'category.NO_INFORMATION' }]

interface TimelineProps {
  readonly area: LookedUpArea
}

/** The statements of an area as an ordered list of years, plus a note on uncovered years. */
export function Timeline({ area }: TimelineProps) {
  const { t, i18n } = useTranslation()
  const note = uncoveredNote(area)

  return (
    <>
      {/* The parts of a row are stacked by the grid; a hidden ", " keeps them apart for screen readers. */}
      <ol className="timeline">
        {timelineOf(area).map((row) => (
          <li key={row.year} className="timeline__row">
            <span className="timeline__year">{yearLabel(row, t)}</span>{' '}
            {partsOf(row).map((part, index) => (
              <span key={part.key} className="timeline__text">
                {index > 0 && <span className="visually-hidden">, </span>}
                {translate(t, part)}
              </span>
            ))}
          </li>
        ))}
      </ol>
      {note && (
        <p className="timeline__note">
          {t('result.uncoveredNote', { years: formatYears(note, i18n.resolvedLanguage) })}
        </p>
      )}
    </>
  )
}

type Translate = ReturnType<typeof useTranslation>['t']

function yearLabel({ year, statement }: TimelineRow, t: Translate): string {
  return statement?.kind === 'TARGET' ? t('result.targetYear', { year }) : String(year)
}

// The keys are checked against the catalog when the parts are built. i18next cannot match a union
// of keys to their individual parameters, so the call is widened once here.
function translate(t: Translate, part: TextPart): string {
  return (t as unknown as (key: TextKey, params?: TextPart['params']) => string)(part.key, part.params)
}

function partsOf({ statement }: TimelineRow): readonly TextPart[] {
  return statement ? describeStatement(statement) : NO_STATEMENT
}

function formatYears(years: readonly number[], language: string | undefined): string {
  return new Intl.ListFormat(language, { type: 'conjunction' }).format(years.map(String))
}
