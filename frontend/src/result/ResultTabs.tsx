import type { ReactNode } from 'react'
import type { ResultTopic } from './resultTopics.ts'

interface ResultTabsProps {
  readonly selected: ResultTopic
  readonly onSelect: (topic: ResultTopic) => void
  readonly panels: Readonly<Record<ResultTopic, ReactNode>>
}

/** STUB (#196): shows nothing yet; the implementation adds the tab list and one panel per topic. */
export function ResultTabs(_props: ResultTabsProps): ReactNode {
  return null
}
