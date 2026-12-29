import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it } from 'vitest'
import { shownTextsOf } from '../test/shownTexts.ts'
import { Answer } from './Answer.tsx'

const ANSWER = 'Up to 12 kWp possible'
const LIMITS = 'Estimate for the whole building'
const DETAILS = 'It does not replace an inspection of the roof.'

function renderWithDetails(): HTMLDetailsElement {
  const { container } = render(
    <Answer answer={ANSWER} limits={LIMITS}>
      <p>{DETAILS}</p>
    </Answer>,
  )
  const row = container.querySelector('details')
  if (row === null) {
    throw new Error('there is no row that opens')
  }
  return row
}

describe('Answer (#170)', () => {
  it.each([
    { name: 'an answer with limits', limits: LIMITS, text: `${ANSWER} ${LIMITS}` },
    { name: 'an answer alone', limits: undefined, text: ANSWER },
  ])('given $name and no details, when it is shown, then it is text without anything to open', ({ limits, text }) => {
    const { container } = render(<Answer answer={ANSWER} limits={limits} />)

    expect(shownTextsOf(container)).toEqual({ visible: text, details: undefined })
    expect(container.querySelector('.answer__value')).toHaveTextContent(ANSWER)
    expect(container.querySelector('summary, button')).toBeNull()
  })

  it('given details, when it is shown, then answer and limits are visible in a closed row and the details are not', () => {
    const row = renderWithDetails()

    expect(row).toHaveClass('answer')
    expect(row).not.toHaveAttribute('open')
    const summary = row.querySelector('summary')
    expect(summary?.querySelector('.answer__value')).toHaveTextContent(ANSWER)
    expect(summary?.querySelector('.answer__limits')).toHaveTextContent(LIMITS)
    expect(screen.getByText(ANSWER)).toBeVisible()
    expect(screen.getByText(LIMITS)).toBeVisible()
    expect(screen.getByText(DETAILS)).not.toBeVisible()
    expect(summary).not.toHaveTextContent(DETAILS)
  })

  it('given details without limits, when it is shown, then the summary has only the answer', () => {
    const { container } = render(<Answer answer={ANSWER}>{DETAILS}</Answer>)

    expect(shownTextsOf(container)).toEqual({ visible: ANSWER, details: DETAILS })
    expect(container.querySelector('.answer__limits')).toBeNull()
  })

  it.each([ANSWER, LIMITS])('given a closed row, when "%s" is clicked twice, then the details open and close again', async (text) => {
    const user = userEvent.setup()
    const row = renderWithDetails()

    await user.click(screen.getByText(text))
    expect(row).toHaveAttribute('open')
    expect(screen.getByText(DETAILS)).toBeVisible()

    await user.click(screen.getByText(text))
    expect(row).not.toHaveAttribute('open')
    expect(screen.getByText(DETAILS)).not.toBeVisible()
  })
})
