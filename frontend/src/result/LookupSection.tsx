import { type ReactNode, useId } from 'react'
import { useTranslation } from 'react-i18next'
import { SectionIcon, type SectionIconName } from './SectionIcon.tsx'
import type { Lookup } from './useLookup.ts'

interface LookupSectionProps<Answer> {
  readonly title: string
  readonly icon: SectionIconName
  readonly failedText: string
  readonly lookup: Lookup<Answer>
  /** Renders the answer; until then the section shows its state as text. */
  readonly children: (response: Answer) => ReactNode
}

/** A section of the result panel that shows the state of its lookup; sections may share one lookup. */
export function LookupSection<Answer>({ title, icon, failedText, lookup, children }: LookupSectionProps<Answer>) {
  const { t } = useTranslation()
  const headingId = useId()

  return (
    <section aria-labelledby={headingId}>
      <h2 id={headingId} className="result-panel__title">
        <SectionIcon name={icon} />
        {title}
      </h2>
      <div aria-live="polite">
        {lookup.response === undefined ? (
          <p className="result-panel__text">{lookup.status === 'failed' ? failedText : t('result.loading')}</p>
        ) : (
          children(lookup.response)
        )}
      </div>
    </section>
  )
}
