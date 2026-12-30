// Uses the tabs of the result (#196) the way a user does.
import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'

/** Selects a tab of the result with a click. */
export async function openTab(name: string): Promise<void> {
  await userEvent.setup().click(screen.getByRole('tab', { name }))
}

/** The panel that a tab controls, also while it is hidden. */
export function panelOfTab(name: string): HTMLElement {
  const id = screen.getByRole('tab', { name }).getAttribute('aria-controls')
  const panel = id === null ? null : document.getElementById(id)
  if (panel === null) {
    throw new Error(`the tab ${name} controls no panel`)
  }
  return panel
}
