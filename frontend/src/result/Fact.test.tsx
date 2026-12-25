import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { Fact } from './Fact.tsx'

describe('Fact', () => {
  it('given a title and a text, when the fact is shown, then the text is a paragraph directly after the heading', () => {
    render(<Fact title="Building type">Mostly terraced houses</Fact>)

    const heading = screen.getByRole('heading', { level: 3, name: 'Building type' })
    const text = screen.getByRole('paragraph')
    expect(text).toHaveTextContent(/^Mostly terraced houses$/)
    expect(heading.nextElementSibling).toBe(text)
  })

  it('given a text with an emphasised part, when the fact is shown, then the emphasis is kept', () => {
    render(
      <Fact title="Ground-source heat pump">
        <strong>64 % of the buildings</strong> in this area
      </Fact>,
    )

    expect(screen.getByRole('paragraph')).toHaveTextContent(/^64 % of the buildings in this area$/)
    expect(screen.getByText('64 % of the buildings').tagName).toBe('STRONG')
  })
})
