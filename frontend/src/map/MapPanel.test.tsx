import { act, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useState } from 'react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { i18n } from '../i18n/i18n.ts'
import { stubMatchMedia } from '../test/mediaQueries.ts'
import type { BaseYear } from './baseYears.ts'
import { MapPanel } from './MapPanel.tsx'

const HAMBURG_NOTE = 'The Hamburg heat plan only has a statement for 2040. In other years Hamburg is hatched.'

const LEGEND_TEXTS = [
  'Heat network exists',
  'Heat network planned',
  'Heat network possible',
  'Decentralised supply (each building has its own heating)',
  'No relevant heat demand',
  'No information',
  'Unknown value in the source data',
]

const LEGEND_COLORS = [
  { text: 'Heat network exists', rgb: '165, 15, 60' },
  { text: 'Heat network planned', rgb: '239, 108, 26' },
  { text: 'Heat network possible', rgb: '244, 194, 13' },
  { text: 'Decentralised supply (each building has its own heating)', rgb: '91, 75, 181' },
]

function renderPanel(baseYear: BaseYear = 2040) {
  const onBaseYearChange = vi.fn<(year: BaseYear) => void>()
  render(<MapPanel baseYear={baseYear} onBaseYearChange={onBaseYearChange} />)
  return { onBaseYearChange }
}

/** Keeps the selected year like the app does. */
function PanelWithState({ onChange }: { readonly onChange: (year: BaseYear) => void }) {
  const [year, setYear] = useState<BaseYear>(2040)
  return (
    <MapPanel
      baseYear={year}
      onBaseYearChange={(next) => {
        onChange(next)
        setYear(next)
      }}
    />
  )
}

/** The year selector: a fieldset has the role group, an ARIA radio group the role radiogroup. */
function yearSelector(name: string): HTMLElement {
  return screen.queryByRole('radiogroup', { name }) ?? screen.getByRole('group', { name })
}

function legend(summary = 'Legend'): HTMLDetailsElement {
  const details = screen.getByText(summary).closest('details')
  expect(details).not.toBeNull()
  return details!
}

function legendItems(summary?: string): HTMLElement[] {
  return within(legend(summary)).getAllByRole('listitem', { hidden: true })
}

describe('MapPanel', () => {
  afterEach(async () => {
    await act(async () => {
      await i18n.changeLanguage('en')
    })
  })

  describe('year selector', () => {
    it('given 2040, when the panel is shown, then it offers the five years with 2040 selected', () => {
      renderPanel()

      const panel = screen.getByRole('region', { name: 'Map view' })
      expect(panel).toContainElement(yearSelector('Year'))
      const years = within(yearSelector('Year')).getAllByRole<HTMLInputElement>('radio')
      expect(years.map((radio) => radio.labels?.[0]?.textContent?.trim())).toEqual(['2025', '2030', '2035', '2040', '2045'])
      expect(screen.getByRole('radio', { name: '2040' })).toBeChecked()
      expect(screen.getAllByRole('radio', { checked: true })).toHaveLength(1)
    })

    it('given 2040, when the user clicks 2025, then the panel reports 2025', async () => {
      const { onBaseYearChange } = renderPanel()

      await userEvent.click(screen.getByRole('radio', { name: '2025' }))

      expect(onBaseYearChange).toHaveBeenCalledExactlyOnceWith(2025)
    })

    it('given 2040, when the user presses the arrow keys, then the year changes without a mouse', async () => {
      const onChange = vi.fn<(year: BaseYear) => void>()
      render(<PanelWithState onChange={onChange} />)

      await userEvent.tab()
      expect(screen.getByRole('radio', { name: '2040' })).toHaveFocus()
      await userEvent.keyboard('{ArrowRight}')
      expect(screen.getByRole('radio', { name: '2045' })).toBeChecked()
      await userEvent.keyboard('{ArrowLeft}{ArrowLeft}')

      expect(screen.getByRole('radio', { name: '2035' })).toBeChecked()
      expect(onChange.mock.calls).toEqual([[2045], [2040], [2035]])
    })
  })

  describe('Hamburg note', () => {
    it.each([2025, 2030, 2035, 2045] as const)('given %i, when the panel is shown, then it says that Hamburg has no statement', (year) => {
      renderPanel(year)

      expect(screen.getByText(HAMBURG_NOTE)).toBeInTheDocument()
    })

    it('given 2040, when the panel is shown, then there is no Hamburg note', () => {
      renderPanel(2040)

      expect(screen.getByRole('radio', { name: '2040' })).toBeInTheDocument()
      expect(screen.queryByText(/Hamburg/)).not.toBeInTheDocument()
    })
  })

  describe('legend', () => {
    it('given the categories, when the legend is shown, then it explains each in plain language', () => {
      renderPanel()

      expect(legendItems().map((item) => item.textContent?.trim())).toEqual(LEGEND_TEXTS)
    })

    it.each(LEGEND_COLORS)('given "$text", when the legend is shown, then its entry has the colour of the map', ({ text, rgb }) => {
      renderPanel()

      const entry = legendItems().find((item) => item.textContent?.trim() === text)
      const colors = [...(entry?.querySelectorAll('*') ?? [])].flatMap((element) => {
        const { backgroundColor, fill } = getComputedStyle(element)
        return [backgroundColor, fill]
      })
      expect(colors).toContainEqual(expect.stringContaining(rgb))
    })

    it.each([
      { width: 1280, height: 800 },
      { width: 801, height: 481 },
    ])('given a viewport of $width x $height, when the panel is shown, then the legend is open', (viewport) => {
      stubMatchMedia(viewport)
      renderPanel()

      expect(legend()).toHaveAttribute('open')
    })

    it.each([
      { device: 'a phone', width: 375, height: 700 },
      { device: 'a phone in landscape', width: 844, height: 390 },
      { device: 'the highest low viewport', width: 1280, height: 480 },
    ])('given $device, when the panel is shown, then the legend is closed until the user opens it', async (viewport) => {
      stubMatchMedia(viewport)
      renderPanel()
      expect(legend()).not.toHaveAttribute('open')

      await userEvent.click(screen.getByText('Legend'))

      expect(legend()).toHaveAttribute('open')
    })
  })

  it('given German as language, when the panel is shown, then all its texts are German', async () => {
    await act(async () => {
      await i18n.changeLanguage('de')
    })

    renderPanel(2025)

    const panel = screen.getByRole('region', { name: 'Kartenansicht' })
    expect(panel).toContainElement(yearSelector('Jahr'))
    expect(
      within(panel).getByText(
        'Der Hamburger Wärmeplan macht nur für 2040 eine Aussage. In anderen Jahren ist Hamburg schraffiert.',
      ),
    ).toBeInTheDocument()
    expect(legendItems('Legende')[1]).toHaveTextContent('Wärmenetz geplant')
  })
})
