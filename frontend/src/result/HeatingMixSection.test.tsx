import { act, render, screen, within } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import type { BuildingCheckLookupResponse } from '../api/types.ts'
import { i18n } from '../i18n/i18n.ts'
import {
  hamburgHeatingMix,
  heatingMixOf,
  type HeatingShares,
  mixedHeatingResponse,
  noHeatingMix,
} from '../test/buildingCheckFixtures.ts'
import { shownTextsOf, withoutSentence } from '../test/shownTexts.ts'
import { HeatingMixSection } from './HeatingMixSection.tsx'

type Language = 'en' | 'de'

const TEXTS = {
  en: {
    title: 'Heating today',
    heatNetwork: 'Heat network',
    fossil: 'Natural gas, oil or coal',
    electric: 'Electricity, for example heat pump or night storage heater',
    biogenic: 'Wood, pellets or biomethane',
    unknown: 'Heating not known',
    limits: 'Share of the buildings in the whole area, mostly as of 2022',
    unknownShare: (percent: number) => `For ${percent} % of the buildings, the heating is not known.`,
    note:
      'The values describe the existing heating, not the heat plan and not the single building. ' +
      'They come mostly from the 2022 census. Things may have changed since then.',
    allUnknown: 'For this area, the data do not say how the buildings are heated.',
    noInformation: 'The data have no information on this.',
    nearest: 'The data have no information for this address itself. The values are for the nearest area.',
    failed: 'The information on heating today could not be loaded. Please try again later.',
  },
  de: {
    title: 'Heizungen heute',
    heatNetwork: 'Wärmenetz',
    fossil: 'Erdgas, Heizöl oder Kohle',
    electric: 'Strom, zum Beispiel Wärmepumpe oder Nachtspeicherheizung',
    biogenic: 'Holz, Pellets oder Biomethan',
    unknown: 'Heizung nicht bekannt',
    limits: 'Anteil der Gebäude im ganzen Gebiet, meist Stand 2022',
    unknownShare: (percent: number) => `Bei ${percent} % der Gebäude ist die Heizung nicht bekannt.`,
    note:
      'Die Werte beschreiben den Bestand, nicht den Wärmeplan und nicht das einzelne Gebäude. ' +
      'Die meisten stammen aus dem Zensus 2022. Seitdem kann sich etwas geändert haben.',
    allUnknown: 'Für dieses Gebiet ist in den Daten nicht bekannt, wie die Gebäude heizen.',
    noInformation: 'Dazu enthalten die Daten keine Angabe.',
    nearest:
      'Für diese Adresse selbst enthalten die Daten keine Angabe. Die Werte gelten für das nächstgelegene Gebiet.',
    failed: 'Die Angaben zu den Heizungen heute konnten nicht geladen werden. Bitte später noch einmal versuchen.',
  },
} as const

const { heatNetwork: HEAT_NETWORK, fossil: FOSSIL, electric: ELECTRIC, biogenic: BIOGENIC, unknown: UNKNOWN } = TEXTS.en
const LOADING = 'Loading…'
const ROW_TEXT = /^(.*?)\s*(\d+)\u00a0%$/

const ALL_TYPES: HeatingShares = {
  heatNetworkPercent: 24,
  electricPercent: 9,
  biogenicPercent: 3,
  fossilPercent: 59,
  unknownPercent: 5,
}

function section(language: Language = 'en'): HTMLElement {
  return screen.getByRole('region', { name: TEXTS[language].title })
}

function shown(language: Language = 'en') {
  return shownTextsOf(section(language))
}

/** The rows of the details, which are closed at first. */
function rows(): HTMLElement[] {
  return within(section()).getAllByRole('listitem', { hidden: true })
}

/** The rows in reading order as "name: percent". A row without a non-breaking space before "%" is returned as it is. */
function rowTexts(): string[] {
  return rows().map((row) => (row.textContent ?? '').trim().replace(ROW_TEXT, '$1: $2'))
}

function renderAnswer(response: BuildingCheckLookupResponse): void {
  render(<HeatingMixSection lookup={{ status: 'answer', response }} />)
}

function renderShares(shares: HeatingShares): void {
  renderAnswer(hamburgHeatingMix(heatingMixOf(shares)))
}

// The criteria numbers are those of US-304 (#111).
describe('HeatingMixSection', () => {
  afterEach(async () => {
    await act(async () => {
      await i18n.changeLanguage('en')
    })
  })

  describe.each(['en', 'de'] as const)('given the language %s (AC6)', (language) => {
    const texts = TEXTS[language]

    beforeEach(async () => {
      await act(async () => {
        await i18n.changeLanguage(language)
      })
    })

    it('AC1 and AC2: given all heating types, when the section is shown, then the largest share with area and year is visible, and the details have all shares and the note about plan and building', () => {
      renderShares(ALL_TYPES)

      expect(shown(language)).toEqual({
        visible: `59 % ${texts.fossil} ${texts.limits}`,
        details: [
          `${texts.fossil} 59 %`,
          `${texts.heatNetwork} 24 %`,
          `${texts.electric} 9 %`,
          `${texts.biogenic} 3 %`,
          `${texts.unknown} 5 %`,
          texts.note,
        ].join(' '),
      })
    })

    it('#170: given an unknown share above the largest known one, when the section is shown, then this is visible, too', () => {
      renderShares({ fossilPercent: 40, heatNetworkPercent: 9, unknownPercent: 51 })

      expect(shown(language).visible).toBe(`40 % ${texts.fossil} ${texts.limits} ${texts.unknownShare(51)}`)
    })

    it.each<{ name: string; response: BuildingCheckLookupResponse; text: string }>([
      {
        name: 'an unknown share of 100 %',
        response: hamburgHeatingMix(heatingMixOf({ unknownPercent: 100 })),
        text: texts.allUnknown,
      },
      { name: 'no heating mix (AC3)', response: hamburgHeatingMix(noHeatingMix), text: texts.noInformation },
    ])('given $name, when the section is shown, then one sentence says so, without anything to open', ({ response, text }) => {
      renderAnswer(response)

      expect(shown(language)).toEqual({ visible: text, details: undefined })
    })

    it('nearest area: given the shares of the nearest area, when the section is shown, then a visible hint says so', () => {
      renderAnswer(hamburgHeatingMix(heatingMixOf({ fossilPercent: 100 }, { relation: 'NEAREST' })))

      expect(withoutSentence(shown(language).visible, texts.nearest)).toBe(`100 % ${texts.fossil} ${texts.limits}`)
    })

    it('given a failed lookup, when the section is shown, then it only says that the information could not be loaded', () => {
      render(<HeatingMixSection lookup={{ status: 'failed' }} />)

      expect(shown(language)).toEqual({ visible: texts.failed, details: undefined })
    })
  })

  it('AC3: given an answer without the field, when the section is shown, then it says that the data have no information', () => {
    renderAnswer({ city: 'HAMBURG' })

    expect(shown()).toEqual({ visible: TEXTS.en.noInformation, details: undefined })
  })

  it('nearest area: given an unknown share of 100 % in the nearest area, when the section is shown, then the hint is still visible', () => {
    renderAnswer(hamburgHeatingMix(heatingMixOf({ unknownPercent: 100 }, { relation: 'NEAREST' })))

    expect(withoutSentence(shown().visible, TEXTS.en.nearest)).toBe(TEXTS.en.allUnknown)
  })

  it.each<{ name: string; shares: HeatingShares; answer: string; expected: string[] }>([
    {
      name: 'five different shares',
      shares: { heatNetworkPercent: 11, electricPercent: 13, biogenicPercent: 17, fossilPercent: 12, unknownPercent: 47 },
      answer: `17 % ${BIOGENIC}`,
      expected: [`${BIOGENIC}: 17`, `${ELECTRIC}: 13`, `${FOSSIL}: 12`, `${HEAT_NETWORK}: 11`, `${UNKNOWN}: 47`],
    },
    {
      name: 'a share with one digit and one with two digits',
      shares: { heatNetworkPercent: 9, biogenicPercent: 10, fossilPercent: 81 },
      answer: `81 % ${FOSSIL}`,
      expected: [`${FOSSIL}: 81`, `${BIOGENIC}: 10`, `${HEAT_NETWORK}: 9`],
    },
    {
      name: 'five equal shares',
      shares: { heatNetworkPercent: 20, electricPercent: 20, biogenicPercent: 20, fossilPercent: 20, unknownPercent: 20 },
      answer: `20 % ${HEAT_NETWORK}`,
      expected: [`${HEAT_NETWORK}: 20`, `${FOSSIL}: 20`, `${ELECTRIC}: 20`, `${BIOGENIC}: 20`, `${UNKNOWN}: 20`],
    },
    {
      name: 'two equal shares above a smaller one',
      shares: { heatNetworkPercent: 10, electricPercent: 45, fossilPercent: 45 },
      answer: `45 % ${FOSSIL}`,
      expected: [`${FOSSIL}: 45`, `${ELECTRIC}: 45`, `${HEAT_NETWORK}: 10`],
    },
    {
      name: 'an unknown share of 99 %',
      shares: { fossilPercent: 1, unknownPercent: 99 },
      answer: `1 % ${FOSSIL}`,
      expected: [`${FOSSIL}: 1`, `${UNKNOWN}: 99`],
    },
    {
      name: 'only one heating type',
      shares: { heatNetworkPercent: 100 },
      answer: `100 % ${HEAT_NETWORK}`,
      expected: [`${HEAT_NETWORK}: 100`],
    },
  ])('AC1: given $name, when the section is shown, then the answer is the first known share, "not known" is last and types with 0 % are left out', ({ shares, answer, expected }) => {
    renderShares(shares)

    expect(shown().visible.startsWith(`${answer} ${TEXTS.en.limits}`), shown().visible).toBe(true)
    expect(rowTexts()).toEqual(expected)
  })

  it.each([
    { name: 'as large as', fossilPercent: 50, unknownPercent: 50 },
    { name: 'smaller than', fossilPercent: 51, unknownPercent: 49 },
  ])('#170: given an unknown share $name the largest known one, when the section is shown, then it is only named in the details', ({ fossilPercent, unknownPercent }) => {
    renderShares({ fossilPercent, unknownPercent })

    expect(shown().visible).toBe(`${fossilPercent} % ${FOSSIL} ${TEXTS.en.limits}`)
    expect(rowTexts()).toContain(`${UNKNOWN}: ${unknownPercent}`)
  })

  it('#170: given a heating mix, when the section is shown, then the answer is emphasised and keeps number and percent sign together', () => {
    renderAnswer(mixedHeatingResponse)

    expect(section().querySelector('.answer__value')?.textContent).toMatch(/^62\u00a0% /)
  })

  describe('bars', () => {
    it('given shares with a sum of 99, when the section is shown, then shares and bars are not scaled', () => {
      renderShares({ heatNetworkPercent: 33, electricPercent: 33, fossilPercent: 33 })

      expect(rowTexts()).toEqual([`${HEAT_NETWORK}: 33`, `${FOSSIL}: 33`, `${ELECTRIC}: 33`])
      expect(rows().map(fillWidth)).toEqual(['33%', '33%', '33%'])
    })

    it('given several heating types, when a screen reader reads the rows, then the bars are as long as the shares, but hidden, and the percentages are text outside of them', () => {
      renderAnswer(mixedHeatingResponse)

      expect(rows().map(fillWidth)).toEqual(['62%', '24%', '9%', '5%'])
      expect(rowTexts()).toEqual([`${FOSSIL}: 62`, `${HEAT_NETWORK}: 24`, `${ELECTRIC}: 9`, `${UNKNOWN}: 5`])
      for (const row of rows()) {
        const bar = row.querySelector('.heating-mix__bar')
        expect(bar).toHaveAttribute('aria-hidden', 'true')
        expect(bar).toHaveTextContent(/^$/)
      }
    })
  })

  it('given a pending lookup, when the answer arrives, then it replaces "Loading…" in the same live region', () => {
    const { rerender } = render(<HeatingMixSection lookup={{ status: 'loading' }} />)
    const live = section().querySelector<HTMLElement>('[aria-live="polite"]')
    expect(live).toHaveTextContent(LOADING)

    rerender(<HeatingMixSection lookup={{ status: 'answer', response: mixedHeatingResponse }} />)

    expect(live).toHaveTextContent(FOSSIL)
    expect(live).not.toHaveTextContent(LOADING)
  })

  it('#170: given the section, when it is shown, then its heading has the icon of the heating and stands outside of the row that opens', () => {
    renderAnswer(mixedHeatingResponse)

    const heading = within(section()).getByRole('heading', { level: 2, name: TEXTS.en.title })
    expect(heading.querySelector('.section-icon')).toHaveAttribute('data-icon', 'heatingToday')
    expect(heading.closest('details')).toBeNull()
  })
})

function fillWidth(row: HTMLElement): string | undefined {
  return row.querySelector<HTMLElement>('.heating-mix__bar .heating-mix__fill')?.style.width
}
