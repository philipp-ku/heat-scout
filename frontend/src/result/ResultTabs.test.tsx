import { act, createEvent, fireEvent, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useState } from 'react'
import { afterEach, describe, expect, it } from 'vitest'
import { i18n } from '../i18n/i18n.ts'
import { openTab, panelOfTab } from '../test/resultTabs.ts'
import { ResultTabs } from './ResultTabs.tsx'
import type { ResultTopic } from './resultTopics.ts'

const HEAT = 'Heat'
const PHOTOVOLTAICS = 'Photovoltaics'

/** The tabs with the state that the app keeps for them. */
function StatefulTabs() {
  const [selected, setSelected] = useState<ResultTopic>('heat')
  return (
    <ResultTabs
      selected={selected}
      onSelect={setSelected}
      panels={{
        heat: (
          <>
            <button type="button">Inside heat</button>
            <details>
              <summary>Row of heat</summary>
              <p>Explanation of heat</p>
            </details>
          </>
        ),
        photovoltaics: <button type="button">Inside photovoltaics</button>,
      }}
    />
  )
}

function renderTabs() {
  return render(<StatefulTabs />)
}

function tab(name: string): HTMLElement {
  return screen.getByRole('tab', { name })
}

/** Exactly this tab is selected, is the only one in the tab order and shows its panel. */
function expectSelected(name: string): void {
  const other = name === HEAT ? PHOTOVOLTAICS : HEAT
  expect(tab(name)).toHaveAttribute('aria-selected', 'true')
  expect(tab(name)).toHaveAttribute('tabindex', '0')
  expect(panelOfTab(name)).toBeVisible()
  expect(tab(other)).toHaveAttribute('aria-selected', 'false')
  expect(tab(other)).toHaveAttribute('tabindex', '-1')
  expect(panelOfTab(other)).not.toBeVisible()
}

describe('ResultTabs (#196)', () => {
  afterEach(async () => {
    await act(async () => {
      await i18n.changeLanguage('en')
    })
  })

  it.each([
    { language: 'en', label: 'Topics', names: ['Heat', 'Photovoltaics'] },
    { language: 'de', label: 'Themen', names: ['Wärme', 'Photovoltaik'] },
  ])('AC1, AC6: given the language $language, when the tabs are shown, then a named tab list has the two tabs and the first one is selected', async ({ language, label, names }) => {
    await act(async () => {
      await i18n.changeLanguage(language)
    })

    renderTabs()

    const tabs = within(screen.getByRole('tablist', { name: label })).getAllByRole('tab')
    expect(tabs.map(({ textContent }) => textContent)).toEqual(names)
    expect(tabs.map((shown) => shown.getAttribute('aria-selected'))).toEqual(['true', 'false'])
  })

  it('AC6: given the tabs, when a screen reader reads them, then each tab controls its own panel and the panel has the name of its tab', async () => {
    renderTabs()
    const [heat, photovoltaics] = [panelOfTab(HEAT), panelOfTab(PHOTOVOLTAICS)]

    expect(heat).not.toBe(photovoltaics)
    for (const panel of [heat, photovoltaics]) {
      expect(panel).toHaveAttribute('role', 'tabpanel')
      expect(panel).toHaveClass('result-panel')
    }
    expect(heat).toHaveAttribute('aria-labelledby', tab(HEAT).id)
    expect(photovoltaics).toHaveAttribute('aria-labelledby', tab(PHOTOVOLTAICS).id)
    expect(screen.getByRole('tabpanel', { name: HEAT })).toBe(heat)
    await openTab(PHOTOVOLTAICS)
    expect(screen.getByRole('tabpanel', { name: PHOTOVOLTAICS })).toBe(photovoltaics)
  })

  it('AC2, AC3: given the tabs, when they are clicked, then only the content of the clicked one can be reached', async () => {
    renderTabs()
    expectSelected(HEAT)
    expect(screen.getByRole('button')).toHaveAccessibleName('Inside heat')

    await openTab(PHOTOVOLTAICS)
    expectSelected(PHOTOVOLTAICS)
    expect(screen.getByRole('button')).toHaveAccessibleName('Inside photovoltaics')

    await openTab(HEAT)
    expectSelected(HEAT)
    expect(screen.getByRole('button')).toHaveAccessibleName('Inside heat')
  })

  it.each([
    { key: 'ArrowRight', from: HEAT, to: PHOTOVOLTAICS },
    { key: 'ArrowRight', from: PHOTOVOLTAICS, to: HEAT },
    { key: 'ArrowLeft', from: PHOTOVOLTAICS, to: HEAT },
    { key: 'ArrowLeft', from: HEAT, to: PHOTOVOLTAICS },
    { key: 'Home', from: PHOTOVOLTAICS, to: HEAT },
    { key: 'Home', from: HEAT, to: HEAT },
    { key: 'End', from: HEAT, to: PHOTOVOLTAICS },
    { key: 'End', from: PHOTOVOLTAICS, to: PHOTOVOLTAICS },
  ])('AC6: given the focus on "$from", when $key is pressed, then "$to" is selected and focused and the page does not scroll', async ({ key, from, to }) => {
    renderTabs()
    await openTab(from)
    expect(tab(from)).toHaveFocus()

    const press = createEvent.keyDown(tab(from), { key })
    fireEvent(tab(from), press)

    expectSelected(to)
    expect(tab(to)).toHaveFocus()
    expect(press.defaultPrevented).toBe(true)
  })

  it('AC6: given the focus on a tab, when another key is pressed, then nothing changes and the key keeps its effect', () => {
    renderTabs()
    act(() => tab(HEAT).focus())

    const press = createEvent.keyDown(tab(HEAT), { key: 'ArrowDown' })
    fireEvent(tab(HEAT), press)

    expectSelected(HEAT)
    expect(tab(HEAT)).toHaveFocus()
    expect(press.defaultPrevented).toBe(false)
  })

  it.each(['altKey', 'ctrlKey', 'metaKey', 'shiftKey'])('AC6: given the focus on a tab, when an arrow key is pressed with %s, then nothing changes and the shortcut of the browser keeps its effect', (modifier) => {
    renderTabs()
    act(() => tab(HEAT).focus())

    const press = createEvent.keyDown(tab(HEAT), { key: 'ArrowRight', [modifier]: true })
    fireEvent(tab(HEAT), press)

    expectSelected(HEAT)
    expect(press.defaultPrevented).toBe(false)
  })

  it.each([
    { name: HEAT, content: 'Inside heat' },
    { name: PHOTOVOLTAICS, content: 'Inside photovoltaics' },
  ])('AC6: given "$name" is selected, when the Tab key is used, then the focus goes from this tab to its panel, into it and back, past the other tab', async ({ name, content }) => {
    const user = userEvent.setup()
    renderTabs()
    await user.click(tab(name))
    act(() => tab(name).blur())

    await user.tab()
    expect(tab(name)).toHaveFocus()
    await user.tab()
    expect(panelOfTab(name)).toHaveFocus()
    await user.tab()
    expect(screen.getByRole('button', { name: content })).toHaveFocus()
    await user.tab({ shift: true })
    expect(panelOfTab(name)).toHaveFocus()
    await user.tab({ shift: true })
    expect(tab(name)).toHaveFocus()
  })

  // Without a control in the panel, the keyboard could not scroll it in Safari.
  it.each([HEAT, PHOTOVOLTAICS])('#193: given "%s" is selected, when its panel is shown, then the panel can be focused', async (name) => {
    renderTabs()

    await openTab(name)

    expect(panelOfTab(name)).toHaveAttribute('tabindex', '0')
  })

  it('given an opened row, when the tab is changed and changed back, then the row is still open', async () => {
    renderTabs()
    await userEvent.setup().click(screen.getByText('Row of heat'))
    expect(screen.getByText('Explanation of heat')).toBeVisible()

    await openTab(PHOTOVOLTAICS)
    expect(screen.getByText('Explanation of heat')).not.toBeVisible()

    await openTab(HEAT)
    expect(screen.getByText('Explanation of heat')).toBeVisible()
  })
})
