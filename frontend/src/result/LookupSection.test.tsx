import { render, screen, within } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { LookupSection } from './LookupSection.tsx'
import type { Lookup } from './useLookup.ts'

const CASES: readonly { state: string; lookup: Lookup<string>; text: string }[] = [
  { state: 'a pending lookup', lookup: { status: 'loading' }, text: 'Loading…' },
  { state: 'a failed lookup', lookup: { status: 'failed' }, text: 'Not available.' },
  { state: 'an answer', lookup: { status: 'answer', response: 'the answer' }, text: 'Shown: the answer' },
]

describe('LookupSection (#170)', () => {
  it.each(CASES)('given $state, when the section is shown, then its icon precedes the title and heading and region are named by the title only', ({ lookup, text }) => {
    render(
      <LookupSection title="Heat pump" icon="heatPump" failedText="Not available." lookup={lookup}>
        {(response) => <p>Shown: {response}</p>}
      </LookupSection>,
    )

    const section = screen.getByRole('region', { name: 'Heat pump' })
    const heading = within(section).getByRole('heading', { level: 2, name: 'Heat pump' })
    expect(heading.firstElementChild).toHaveAttribute('data-icon', 'heatPump')
    expect(heading).toHaveTextContent(/^Heat pump$/)
    expect(section.querySelectorAll('.section-icon')).toHaveLength(1)
    expect(section.querySelector('[aria-live="polite"]')).toHaveTextContent(text)
  })
})
