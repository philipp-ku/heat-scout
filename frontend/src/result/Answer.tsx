import type { ReactNode } from 'react'

/** One or several lines of text; a line that does not apply is undefined. */
type Lines = string | readonly (string | undefined)[]

interface AnswerProps {
  readonly answer: Lines
  /** The limits that a user has to know without opening anything. */
  readonly limits?: Lines
  /** Explanations, closed at first; without them there is nothing to open. */
  readonly children?: ReactNode
}

/** The answer of a result section with its most important limits, and the explanations in a row that opens. */
export function Answer({ answer, limits = [], children }: AnswerProps) {
  const visible = (
    <>
      <TextLines className="answer__value" lines={answer} />
      <TextLines className="answer__limits" lines={limits} />
    </>
  )
  if (!children) {
    return <div className="answer">{visible}</div>
  }
  return (
    <details className="answer">
      <summary className="answer__summary">{visible}</summary>
      <div className="answer__details">{children}</div>
    </details>
  )
}

// Spans, because a summary may only contain phrasing content.
function TextLines({ className, lines }: { readonly className: string; readonly lines: Lines }) {
  const shown = [lines].flat().filter((line) => line !== undefined)
  if (shown.length === 0) {
    return null
  }
  return (
    <span className={className}>
      {shown.map((line) => (
        <span key={line} className="answer__line">
          {line}
        </span>
      ))}
    </span>
  )
}
