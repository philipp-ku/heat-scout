import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { H_PATH, M_PATH, SYMBOL_VIEW_BOX } from '../test/symbolShape.ts'
import { Brand } from './Brand.tsx'

function renderBrand(): { brand: HTMLElement; symbol: SVGElement } {
  const { container } = render(<Brand />)
  return { brand: container.querySelector<HTMLElement>('.brand')!, symbol: container.querySelector('svg')! }
}

describe('Brand (US-702)', () => {
  it('given the logo, when a screen reader reads it, then it finds the name exactly once and no symbol (AC5)', () => {
    const { brand, symbol } = renderBrand()

    expect(brand).toHaveTextContent(/^MyHeatPlan$/)
    expect(screen.getByText('MyHeatPlan').closest('[aria-hidden="true"]')).toBeNull()
    expect(symbol).toHaveAttribute('aria-hidden', 'true')
    expect(brand.parentElement!.querySelectorAll('[aria-label], [aria-labelledby], [title], [alt]')).toHaveLength(0)
  })

  it('given the logo, when it is shown, then its symbol has the agreed shape (AC1)', () => {
    const { symbol } = renderBrand()

    expect(symbol).toHaveAttribute('viewBox', SYMBOL_VIEW_BOX)
    expect([...symbol.querySelectorAll('path')].map((path) => path.getAttribute('d'))).toEqual([M_PATH, H_PATH])
  })
})
