import { act, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useState } from 'react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { i18n } from '../i18n/i18n.ts'
import { stubMatchMedia } from '../test/mediaQueries.ts'
import type { BaseYear, City } from './heatPlans.ts'
import { MapPanel } from './MapPanel.tsx'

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

function renderPanel({ city = 'BERLIN', baseYear = 2040 }: { city?: City; baseYear?: BaseYear } = {}) {
  const onCityChange = vi.fn<(city: City) => void>()
  const onBaseYearChange = vi.fn<(year: BaseYear) => void>()
  render(<MapPanel city={city} onCityChange={onCityChange} baseYear={baseYear} onBaseYearChange={onBaseYearChange} />)
  return { onCityChange, onBaseYearChange }
}

/** Keeps the selected year like the app does. */
function PanelWithState({ onChange }: { readonly onChange: (year: BaseYear) => void }) {
  const [year, setYear] = useState<BaseYear>(2040)
  return (
    <MapPanel
      city="BERLIN"
      onCityChange={() => {}}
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

function planSelector(name = 'Heat plan'): HTMLSelectElement {
  return screen.getByRole<HTMLSelectElement>('combobox', { name })
}

function shownYears(): (string | undefined)[] {
  const years = within(yearSelector('Year')).getAllByRole<HTMLInputElement>('radio')
  return years.map((radio) => radio.labels?.[0]?.textContent?.trim())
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

  describe('heat plan selector', () => {
    it.each<{ city: City; name: string }>([
      { city: 'BERLIN', name: 'Berlin' },
      { city: 'HAMBURG', name: 'Hamburg' },
    ])('given the plan of $name, when the panel is shown, then the list offers both plans and shows $name', ({ city, name }) => {
      renderPanel({ city })

      expect(screen.getByRole('region', { name: 'Map view' })).toContainElement(planSelector())
      expect(within(planSelector()).getAllByRole('option').map((option) => option.textContent)).toEqual(['Berlin', 'Hamburg'])
      expect(planSelector()).toHaveDisplayValue(name)
    })

    it('given the panel, when it is shown, then the plan is above the years', () => {
      renderPanel()

      const position = planSelector().compareDocumentPosition(yearSelector('Year'))
      expect(position & Node.DOCUMENT_POSITION_FOLLOWING).not.toBe(0)
    })

    it.each<{ city: City; choice: string; expected: City }>([
      { city: 'BERLIN', choice: 'Hamburg', expected: 'HAMBURG' },
      { city: 'HAMBURG', choice: 'Berlin', expected: 'BERLIN' },
    ])('given the plan of $city, when the user chooses $choice, then the panel reports only this plan', async ({ city, choice, expected }) => {
      const { onCityChange, onBaseYearChange } = renderPanel({ city })

      await userEvent.selectOptions(planSelector(), choice)

      expect(onCityChange).toHaveBeenCalledExactlyOnceWith(expected)
      expect(onBaseYearChange).not.toHaveBeenCalled()
    })

    // Choosing with the keyboard is up to the browser, see e2e/heat-plans.spec.ts.
    it('given the panel, when the user presses the tab key, then the plan gets the focus before the years', async () => {
      renderPanel()

      await userEvent.tab()
      expect(planSelector()).toHaveFocus()
      await userEvent.tab()

      expect(screen.getByRole('radio', { name: '2040' })).toHaveFocus()
    })
  })

  describe('year selector', () => {
    it('given Berlin and 2040, when the panel is shown, then it offers the five years with 2040 selected', () => {
      renderPanel()

      const panel = screen.getByRole('region', { name: 'Map view' })
      expect(panel).toContainElement(yearSelector('Year'))
      expect(shownYears()).toEqual(['2025', '2030', '2035', '2040', '2045'])
      expect(screen.getByRole('radio', { name: '2040' })).toBeChecked()
      expect(screen.getAllByRole('radio', { checked: true })).toHaveLength(1)
    })

    it('given Hamburg, when the panel is shown, then it offers only 2040, which is selected', () => {
      renderPanel({ city: 'HAMBURG' })

      expect(shownYears()).toEqual(['2040'])
      expect(screen.getByRole('radio', { name: '2040' })).toBeChecked()
    })

    it('given 2040, when the user clicks 2025, then the panel reports 2025', async () => {
      const { onBaseYearChange } = renderPanel()

      await userEvent.click(screen.getByRole('radio', { name: '2025' }))

      expect(onBaseYearChange).toHaveBeenCalledExactlyOnceWith(2025)
    })

    it('given 2040, when the user presses the arrow keys, then the year changes without a mouse', async () => {
      const onChange = vi.fn<(year: BaseYear) => void>()
      render(<PanelWithState onChange={onChange} />)

      act(() => screen.getByRole('radio', { name: '2040' }).focus())
      await userEvent.keyboard('{ArrowRight}')
      expect(screen.getByRole('radio', { name: '2045' })).toBeChecked()
      await userEvent.keyboard('{ArrowLeft}{ArrowLeft}')

      expect(screen.getByRole('radio', { name: '2035' })).toBeChecked()
      expect(onChange.mock.calls).toEqual([[2045], [2040], [2035]])
    })
  })

  it.each<{ city: City; baseYear: BaseYear }>([
    { city: 'BERLIN', baseYear: 2025 },
    { city: 'BERLIN', baseYear: 2045 },
    { city: 'HAMBURG', baseYear: 2040 },
  ])('given $city and $baseYear, when the panel is shown, then no note about Hamburg is shown', (props) => {
    renderPanel(props)

    expect(screen.getByRole('radio', { name: String(props.baseYear) })).toBeChecked()
    expect(screen.queryByText(/statement|hatched/)).not.toBeInTheDocument()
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

    renderPanel()

    const panel = screen.getByRole('region', { name: 'Kartenansicht' })
    expect(panel).toContainElement(yearSelector('Jahr'))
    expect(panel).toContainElement(planSelector('Wärmeplan'))
    expect(within(planSelector('Wärmeplan')).getAllByRole('option').map((option) => option.textContent)).toEqual(['Berlin', 'Hamburg'])
    expect(legendItems('Legende')[1]).toHaveTextContent('Wärmenetz geplant')
  })
})
