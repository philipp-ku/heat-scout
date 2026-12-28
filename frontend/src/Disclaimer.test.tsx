import { act, render, screen, within } from '@testing-library/react'
import { afterEach, describe, expect, it } from 'vitest'
import { Disclaimer } from './Disclaimer.tsx'
import { i18n } from './i18n/i18n.ts'

// US-501, #161.
describe('Disclaimer', () => {
  afterEach(async () => {
    await act(async () => {
      await i18n.changeLanguage('en')
    })
  })

  it.each([
    { language: 'en', text: 'MyHeatPlan is for orientation only and does not replace professional advice.', link: 'Data sources' },
    { language: 'de', text: 'MyHeatPlan dient nur der Orientierung und ersetzt keine fachliche Beratung.', link: 'Datenquellen' },
  ])('AC5: given the language $language, when the disclaimer is shown, then it is one paragraph in this language', async ({ language, text, link }) => {
    await act(async () => {
      await i18n.changeLanguage(language)
    })

    render(<Disclaimer />)

    expect(screen.getByRole('paragraph').textContent).toBe(`${text} ${link}`)
  })

  it.each([
    { language: 'en', name: 'Data sources' },
    { language: 'de', name: 'Datenquellen' },
  ])('#162 AC1, AC3, AC6: given the language $language, when the disclaimer is shown, then it links the sources page in a new tab', async ({ language, name }) => {
    await act(async () => {
      await i18n.changeLanguage(language)
    })

    render(<Disclaimer />)

    const link = within(screen.getByRole('paragraph')).getByRole('link', { name })
    expect(link).toHaveAttribute('href', '/sources.html')
    expect(link).toHaveAttribute('target', '_blank')
    expect(link).toHaveAttribute('rel', 'noopener noreferrer')
  })
})
