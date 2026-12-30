import { type KeyboardEvent, type ReactNode, useId, useRef } from 'react'
import { useTranslation } from 'react-i18next'
import './ResultTabs.css'
import { RESULT_TOPICS, type ResultTopic } from './resultTopics.ts'

interface ResultTabsProps {
  readonly selected: ResultTopic
  readonly onSelect: (topic: ResultTopic) => void
  readonly panels: Readonly<Record<ResultTopic, ReactNode>>
}

/** The result of an address, split by topic. The hidden panel stays mounted, so its opened rows stay open. */
export function ResultTabs({ selected, onSelect, panels }: ResultTabsProps) {
  const { t } = useTranslation()
  const tabs = useRef<Partial<Record<ResultTopic, HTMLButtonElement | null>>>({})
  const id = useId()

  function selectWithKey(event: KeyboardEvent): void {
    // With a modifier, the keys belong to the browser, e.g. Alt and an arrow key to go back.
    const hasModifier = event.altKey || event.ctrlKey || event.metaKey || event.shiftKey
    const topic = topicForKey(event.key, selected)
    if (hasModifier || topic === undefined) {
      return
    }
    event.preventDefault()
    onSelect(topic)
    tabs.current[topic]?.focus()
  }

  return (
    <>
      <div className="result-tabs" role="tablist" aria-label={t('result.tabs.label')} onKeyDown={selectWithKey}>
        {RESULT_TOPICS.map((topic) => (
          <button
            key={topic}
            ref={(element) => {
              tabs.current[topic] = element
            }}
            type="button"
            role="tab"
            id={`${id}-tab-${topic}`}
            className="result-tabs__tab"
            aria-selected={topic === selected}
            aria-controls={`${id}-panel-${topic}`}
            tabIndex={topic === selected ? 0 : -1}
            onClick={() => onSelect(topic)}
          >
            {t(`result.tabs.${topic}`)}
          </button>
        ))}
      </div>
      {RESULT_TOPICS.map((topic) => (
        <div
          key={topic}
          role="tabpanel"
          id={`${id}-panel-${topic}`}
          className="result-panel"
          aria-labelledby={`${id}-tab-${topic}`}
          hidden={topic !== selected}
          // Safari scrolls a panel that has only text with the keyboard only if the panel itself has the focus.
          tabIndex={0}
        >
          {panels[topic]}
        </div>
      ))}
    </>
  )
}

/** The topic that a key selects; the arrow keys continue at the other end. */
function topicForKey(key: string, selected: ResultTopic): ResultTopic | undefined {
  const index = RESULT_TOPICS.indexOf(selected)
  switch (key) {
    case 'ArrowRight':
      return RESULT_TOPICS[(index + 1) % RESULT_TOPICS.length]
    case 'ArrowLeft':
      return RESULT_TOPICS.at(index - 1)
    case 'Home':
      return RESULT_TOPICS[0]
    case 'End':
      return RESULT_TOPICS.at(-1)
    default:
      return undefined
  }
}
