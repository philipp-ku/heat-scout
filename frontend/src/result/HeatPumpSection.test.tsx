import { act, render, screen, within } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import type { BuildingCheckLookupResponse } from '../api/types.ts'
import { i18n } from '../i18n/i18n.ts'
import {
  bothPotentialsResponse,
  hamburgPotentials,
  nearestPotentialsResponse,
  noPotential,
  noPotentialsResponse,
  onlyAirSourceResponse,
  potentialOf,
} from '../test/buildingCheckFixtures.ts'
import { plainText, shownTextsOf, withoutSentence } from '../test/shownTexts.ts'
import { HeatPumpSection } from './HeatPumpSection.tsx'

type Language = 'en' | 'de'

const TEXTS = {
  en: {
    title: 'Heat pump',
    air: (percent: number) => `Air-source: ${percent} % of the buildings`,
    ground: (percent: number) => `Ground-source: ${percent} % of the buildings`,
    noAir: 'Air-source: no information',
    noGround: 'Ground-source: no information',
    limits: 'This share of the buildings in the area could theoretically be heated with it.',
    mostAreas: 'For air-source heat pumps, 100 % applies in most areas of Hamburg.',
    note:
      'The value is not about the single building. A heat pump may be possible even if the value is low. ' +
      'A specialist company can assess whether it suits the building.',
    nearest: 'The data have no information for this address itself. The values are for the nearest area.',
    noInformation: 'The data have no information on this. A specialist company can assess whether a heat pump suits the building.',
    loading: 'Loading…',
    failed: 'The information on heat pumps could not be loaded. Please try again later.',
  },
  de: {
    title: 'Wärmepumpe',
    air: (percent: number) => `Luft: ${percent} % der Gebäude`,
    ground: (percent: number) => `Erdwärme: ${percent} % der Gebäude`,
    noAir: 'Luft: keine Angabe',
    noGround: 'Erdwärme: keine Angabe',
    limits: 'So viele Gebäude im Gebiet könnten theoretisch damit beheizt werden.',
    mostAreas: '100 % bei Luftwärmepumpen gelten in den meisten Gebieten Hamburgs.',
    note:
      'Der Wert gilt nicht für das einzelne Gebäude. Auch bei einem niedrigen Wert kann eine Wärmepumpe möglich sein. ' +
      'Ob sie zum Gebäude passt, klärt ein Fachbetrieb.',
    nearest:
      'Für diese Adresse selbst enthalten die Daten keine Angabe. Die Werte gelten für das nächstgelegene Gebiet.',
    noInformation: 'Dazu enthalten die Daten keine Angabe. Ob eine Wärmepumpe zum Gebäude passt, klärt ein Fachbetrieb.',
    loading: 'Wird geladen …',
    failed: 'Die Angaben zu Wärmepumpen konnten nicht geladen werden. Bitte später noch einmal versuchen.',
  },
} as const

function section(language: Language = 'en'): HTMLElement {
  return screen.getByRole('region', { name: TEXTS[language].title })
}

function shown(language: Language = 'en') {
  return shownTextsOf(section(language))
}

function renderAnswer(response: BuildingCheckLookupResponse): void {
  render(<HeatPumpSection lookup={{ status: 'answer', response }} />)
}

// The criteria numbers are those of US-301 (#105).
describe('HeatPumpSection', () => {
  afterEach(async () => {
    await act(async () => {
      await i18n.changeLanguage('en')
    })
  })

  describe.each(['en', 'de'] as const)('given the language %s (AC7)', (language) => {
    const texts = TEXTS[language]

    beforeEach(async () => {
      await act(async () => {
        await i18n.changeLanguage(language)
      })
    })

    it.each<{ name: string; response: BuildingCheckLookupResponse; answer: string; details: string }>([
      {
        name: 'both values',
        response: bothPotentialsResponse,
        answer: `${texts.air(100)} ${texts.ground(64)}`,
        details: `${texts.mostAreas} ${texts.note}`,
      },
      {
        name: '0 %',
        response: hamburgPotentials(potentialOf(0), potentialOf(0)),
        answer: `${texts.air(0)} ${texts.ground(0)}`,
        details: texts.note,
      },
      {
        name: '100 % for ground-source and 99 % for air-source',
        response: hamburgPotentials(potentialOf(100), potentialOf(99)),
        answer: `${texts.air(99)} ${texts.ground(100)}`,
        details: texts.note,
      },
      {
        name: 'only the air-source value (AC4)',
        response: onlyAirSourceResponse,
        answer: `${texts.air(100)} ${texts.noGround}`,
        details: `${texts.mostAreas} ${texts.note}`,
      },
      {
        name: 'only the ground-source value (AC4)',
        response: hamburgPotentials(potentialOf(64), noPotential),
        answer: `${texts.noAir} ${texts.ground(64)}`,
        details: texts.note,
      },
    ])('AC1 to AC3: given $name, when the section is shown, then shares and "theoretically" are visible, and the details explain them', ({ response, answer, details }) => {
      renderAnswer(response)

      expect(shown(language)).toEqual({ visible: `${answer} ${texts.limits}`, details })
    })

    it('AC4: given no value, when the section is shown, then it says once that there is no information, without anything to open', () => {
      renderAnswer(noPotentialsResponse)

      expect(shown(language)).toEqual({ visible: texts.noInformation, details: undefined })
    })

    it.each([
      { name: 'both values', response: nearestPotentialsResponse, answer: `${texts.air(100)} ${texts.ground(64)}` },
      {
        name: 'the only value',
        response: hamburgPotentials(potentialOf(64, { relation: 'NEAREST' }), noPotential),
        answer: `${texts.noAir} ${texts.ground(64)}`,
      },
      {
        name: 'one of two values',
        response: hamburgPotentials(potentialOf(64, { relation: 'NEAREST' }), potentialOf(80)),
        answer: `${texts.air(80)} ${texts.ground(64)}`,
      },
    ])('nearest area: given $name of the nearest area, when the section is shown, then one visible hint says so', ({ response, answer }) => {
      renderAnswer(response)

      expect(withoutSentence(shown(language).visible, texts.nearest)).toBe(`${answer} ${texts.limits}`)
    })

    it('AC6: given a failed lookup, when the section is shown, then it only says that the information could not be loaded', () => {
      render(<HeatPumpSection lookup={{ status: 'failed' }} />)

      expect(shown(language)).toEqual({ visible: texts.failed, details: undefined })
    })
  })

  it('AC4: given an answer without the facts, when the section is shown, then it says that there is no information', () => {
    renderAnswer({ city: 'HAMBURG' })

    expect(shown()).toEqual({ visible: TEXTS.en.noInformation, details: undefined })
  })

  it('given both values, when the section is shown, then the shares are emphasised and keep number and percent sign together', () => {
    renderAnswer(bothPotentialsResponse)

    const value = section().querySelector('.answer__value')
    expect(value?.textContent).toContain('100\u00a0%')
    expect(value?.textContent).toContain('64\u00a0%')
  })

  it('given a pending lookup, when the answer arrives, then it replaces "Loading…" in the same live region', () => {
    const { rerender } = render(<HeatPumpSection lookup={{ status: 'loading' }} />)
    const live = section().querySelector<HTMLElement>('[aria-live="polite"]')
    expect(live).toHaveTextContent(TEXTS.en.loading)

    rerender(<HeatPumpSection lookup={{ status: 'answer', response: bothPotentialsResponse }} />)

    expect(live && plainText(live)).toContain(TEXTS.en.ground(64))
    expect(live).not.toHaveTextContent(TEXTS.en.loading)
  })

  it('#170: given the section, when it is shown, then its heading has the icon of the heat pump and stands outside of the row that opens', () => {
    renderAnswer(bothPotentialsResponse)

    const heading = within(section()).getByRole('heading', { level: 2, name: TEXTS.en.title })
    expect(heading.querySelector('.section-icon')).toHaveAttribute('data-icon', 'heatPump')
    expect(heading.closest('details')).toBeNull()
  })
})
