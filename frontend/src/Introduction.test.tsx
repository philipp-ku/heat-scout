import { act, render, screen } from '@testing-library/react'
import { afterEach, describe, expect, it } from 'vitest'
import brand from '../../docs/brand.md?raw'
import { i18n } from './i18n/i18n.ts'
import { Introduction } from './Introduction.tsx'

/** The claim as decided in the brand basics. */
function documentedClaim(language: 'English' | 'German'): string {
  const [, section] = /^## Claim$([\s\S]*?)^## /m.exec(brand) ?? []
  const [, claim] = new RegExp(`^- \\*\\*${language}:\\*\\* (.+)$`, 'm').exec(section ?? '') ?? []
  if (claim === undefined) {
    throw new Error(`docs/brand.md has no ${language} claim`)
  }
  return claim
}

// US-704, #178.
describe('Introduction', () => {
  afterEach(async () => {
    await act(async () => {
      await i18n.changeLanguage('en')
    })
  })

  it.each([
    {
      language: 'en',
      claim: documentedClaim('English'),
      text: 'For addresses in Berlin and Hamburg, MyHeatPlan shows whether and from when a heat network is planned and what is known about heat pumps.',
    },
    {
      language: 'de',
      claim: documentedClaim('German'),
      text: 'MyHeatPlan zeigt für Adressen in Berlin und Hamburg, ob und ab wann ein Wärmenetz geplant ist und was zu Wärmepumpen bekannt ist.',
    },
  ])('AC1, AC4: given the language $language, when the introduction is shown, then it has the documented claim as main heading and one sentence', async ({ language, claim, text }) => {
    await act(async () => {
      await i18n.changeLanguage(language)
    })

    render(<Introduction />)

    const heading = screen.getByRole('heading', { level: 1 })
    expect(heading).toHaveAccessibleName(claim)
    expect(heading.textContent).toBe(claim)
    expect(screen.getByRole('paragraph').textContent).toBe(text)
  })
})
