import { act, render, screen } from '@testing-library/react'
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
    { language: 'en', text: 'HeatScout is for orientation only and does not replace professional advice.' },
    { language: 'de', text: 'HeatScout dient nur der Orientierung und ersetzt keine fachliche Beratung.' },
  ])('AC5: given the language $language, when the disclaimer is shown, then it is one paragraph in this language', async ({ language, text }) => {
    await act(async () => {
      await i18n.changeLanguage(language)
    })

    render(<Disclaimer />)

    expect(screen.getByRole('paragraph').textContent).toBe(text)
  })
})
