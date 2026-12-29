import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { SectionIcon, type SectionIconName } from './SectionIcon.tsx'

// The record names every icon, so a new icon without a test breaks the type check.
const ICONS: Readonly<Record<SectionIconName, true>> = {
  heatSupply: true,
  heatingToday: true,
  heatPump: true,
  geothermal: true,
  solar: true,
}
const NAMES = Object.keys(ICONS) as SectionIconName[]

function renderIcon(name: SectionIconName): SVGSVGElement {
  const icon = render(<SectionIcon name={name} />).container.querySelector('svg')
  if (icon === null) {
    throw new Error(`the icon ${name} is not drawn`)
  }
  return icon
}

describe('SectionIcon (#170)', () => {
  it.each(NAMES)('given the name %s, when the icon is shown, then it is a drawing that screen readers skip', (name) => {
    const icon = renderIcon(name)

    expect(icon).toHaveClass('section-icon')
    expect(icon).toHaveAttribute('data-icon', name)
    expect(icon).toHaveAttribute('viewBox', '0 0 24 24')
    expect(icon).toHaveAttribute('aria-hidden', 'true')
    expect(icon).toHaveTextContent(/^$/)
    expect(screen.queryByRole('img')).not.toBeInTheDocument()
  })

  it('given all names, when the icons are shown, then each has a shape of its own', () => {
    const shapes = NAMES.map((name) => renderIcon(name).innerHTML)

    expect(shapes).not.toContain('')
    expect(new Set(shapes).size).toBe(NAMES.length)
  })
})
