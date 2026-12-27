import { act, render, screen, within } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import type { BuildingCheckLookupResponse } from '../api/types.ts'
import { i18n } from '../i18n/i18n.ts'
import {
  HEATING_MIX_ATTRIBUTION,
  hamburgHeatingMix,
  heatingMixOf,
  type HeatingShares,
  mixedHeatingResponse,
  noHeatingMix,
} from '../test/buildingCheckFixtures.ts'
import { HeatingMixSection } from './HeatingMixSection.tsx'

const TITLE = 'How buildings in the area of your address are heated'
const INTRO = 'Share of the buildings by type of heating:'
const HEAT_NETWORK = 'Heat network'
const FOSSIL = 'Natural gas, oil or coal'
const ELECTRIC = 'Electricity, for example heat pump or night storage heater'
const BIOGENIC = 'Wood, pellets or biomethane'
const UNKNOWN = 'Heating not known'
const NOTE =
  'The values describe the existing heating in the whole area, not your building and not the heat plan. ' +
  'They come mostly from the 2022 census. Things may have changed since then.'
const ALL_UNKNOWN = 'For this area, the data do not say how the buildings are heated.'
const NO_INFORMATION = 'No information is available.'
const NEAREST_HINT = 'Your address is not in any area of these data. The values of the nearest area are shown.'
const SOURCE = `Source: ${HEATING_MIX_ATTRIBUTION}, dl-de/zero-2-0, Dataset, data modified. Data retrieved on 26 December 2026.`
const LOADING = 'Loading…'
const FAILED = 'The information on current heating is currently unavailable. Please try again later.'

const ROW_TEXT = /^(.*?)\s*(\d+)\u00a0%$/

function section(name = TITLE): HTMLElement {
  return screen.getByRole('region', { name })
}

function rows(): HTMLElement[] {
  return within(screen.getByRole('list')).getAllByRole('listitem')
}

/** The rows in reading order as "name: percent". A row without a non-breaking space before "%" is returned as it is. */
function rowTexts(): string[] {
  return rows().map((row) => (row.textContent ?? '').trim().replace(ROW_TEXT, '$1: $2'))
}

/** The text without white space, so that it does not depend on the elements that hold its parts. */
function compact(text: string | null): string {
  return (text ?? '').replace(/\s+/g, '')
}

/** Checks that the section consists of exactly these texts in this order. */
function expectTexts(texts: readonly string[], name = TITLE): void {
  expect(compact(section(name).textContent)).toBe(compact([name, ...texts].join('')))
}

function renderAnswer(response: BuildingCheckLookupResponse): void {
  render(<HeatingMixSection lookup={{ status: 'answer', response }} />)
}

function renderShares(shares: HeatingShares): void {
  renderAnswer(hamburgHeatingMix(heatingMixOf(shares)))
}

describe('HeatingMixSection', () => {
  afterEach(async () => {
    await act(async () => {
      await i18n.changeLanguage('en')
    })
  })

  describe('AC1 and AC2: shares, note and source', () => {
    it('given several heating types, when the section is shown, then it has the introduction, the shares, the note about area, building and plan, and the source', () => {
      renderAnswer(mixedHeatingResponse)

      expectTexts([INTRO, `${FOSSIL} 62 %`, `${HEAT_NETWORK} 24 %`, `${ELECTRIC} 9 %`, `${UNKNOWN} 5 %`, NOTE, SOURCE])
    })

    it('given a heating mix, when the section is shown, then the source links to its license and its dataset', () => {
      renderAnswer(mixedHeatingResponse)

      const links = within(section()).getAllByRole('link')
      expect(links.map((link) => [link.textContent, link.getAttribute('href')])).toEqual([
        ['dl-de/zero-2-0', 'https://www.govdata.de/dl-de/zero-2-0'],
        ['Dataset', 'https://metaver.de/trefferanzeige?docuuid=d88d258f-60d4-4b6d-ae02-22448cb2cdba'],
      ])
    })

    it.each<{ name: string; shares: HeatingShares; expected: string[] }>([
      {
        name: 'five different shares',
        shares: {
          heatNetworkPercent: 11,
          electricPercent: 13,
          biogenicPercent: 17,
          fossilPercent: 12,
          unknownPercent: 47,
        },
        expected: [`${BIOGENIC}: 17`, `${ELECTRIC}: 13`, `${FOSSIL}: 12`, `${HEAT_NETWORK}: 11`, `${UNKNOWN}: 47`],
      },
      {
        name: 'a share with one digit and one with two digits',
        shares: { heatNetworkPercent: 9, biogenicPercent: 10, fossilPercent: 81 },
        expected: [`${FOSSIL}: 81`, `${BIOGENIC}: 10`, `${HEAT_NETWORK}: 9`],
      },
    ])('given $name, when the section is shown, then the largest share is first and "not known" is last', ({ shares, expected }) => {
      renderShares(shares)

      expect(rowTexts()).toEqual(expected)
    })

    it.each<{ name: string; shares: HeatingShares; expected: string[] }>([
      {
        name: 'five equal shares',
        shares: {
          heatNetworkPercent: 20,
          electricPercent: 20,
          biogenicPercent: 20,
          fossilPercent: 20,
          unknownPercent: 20,
        },
        expected: [`${HEAT_NETWORK}: 20`, `${FOSSIL}: 20`, `${ELECTRIC}: 20`, `${BIOGENIC}: 20`, `${UNKNOWN}: 20`],
      },
      {
        name: 'two equal shares above a smaller one',
        shares: { heatNetworkPercent: 10, electricPercent: 45, fossilPercent: 45 },
        expected: [`${FOSSIL}: 45`, `${ELECTRIC}: 45`, `${HEAT_NETWORK}: 10`],
      },
    ])('given $name, when the section is shown, then equal shares keep the order heat network, fossil, electric, biogenic', ({ shares, expected }) => {
      renderShares(shares)

      expect(rowTexts()).toEqual(expected)
    })

    it('given an unknown share of 99 %, when the section is shown, then it is a row like any other after the known share', () => {
      renderShares({ fossilPercent: 1, unknownPercent: 99 })

      expectTexts([INTRO, `${FOSSIL} 1 %`, `${UNKNOWN} 99 %`, NOTE, SOURCE])
    })

    it('given only one heating type, when the section is shown, then it is the only row and the types with 0 % are left out', () => {
      renderShares({ heatNetworkPercent: 100 })

      expectTexts([INTRO, `${HEAT_NETWORK} 100 %`, NOTE, SOURCE])
      expect(rowTexts()).toEqual([`${HEAT_NETWORK}: 100`])
    })

    it('given shares with a sum of 99, when the section is shown, then shares and bars are not scaled', () => {
      renderShares({ heatNetworkPercent: 33, electricPercent: 33, fossilPercent: 33 })

      expect(rowTexts()).toEqual([`${HEAT_NETWORK}: 33`, `${FOSSIL}: 33`, `${ELECTRIC}: 33`])
      expect(rows().map(fillWidth)).toEqual(['33%', '33%', '33%'])
    })
  })

  describe('bars', () => {
    it('given several heating types, when the section is shown, then every row has a bar as long as its share', () => {
      renderAnswer(mixedHeatingResponse)

      expect(rows().map(fillWidth)).toEqual(['62%', '24%', '9%', '5%'])
    })

    it('given a bar, when a screen reader reads the row, then the bar is hidden and the percentage is text outside of it', () => {
      renderAnswer(mixedHeatingResponse)

      expect(rowTexts()).toEqual([`${FOSSIL}: 62`, `${HEAT_NETWORK}: 24`, `${ELECTRIC}: 9`, `${UNKNOWN}: 5`])
      for (const row of rows()) {
        const bar = row.querySelector('.heating-mix__bar')
        expect(bar).toHaveAttribute('aria-hidden', 'true')
        expect(bar).toHaveTextContent(/^$/)
      }
    })
  })

  describe('heating not known for the whole area', () => {
    it('given an unknown share of 100 %, when the section is shown, then one sentence with the source replaces the list', () => {
      renderShares({ unknownPercent: 100 })

      expectTexts([ALL_UNKNOWN, SOURCE])
      expect(screen.queryByRole('list')).not.toBeInTheDocument()
    })
  })

  describe('AC3: no information', () => {
    it.each<{ name: string; response: BuildingCheckLookupResponse }>([
      { name: 'no heating mix', response: hamburgHeatingMix(noHeatingMix) },
      { name: 'an answer without the field', response: { city: 'HAMBURG' } },
    ])('given $name, when the section is shown, then it only says that no information is available', ({ response }) => {
      renderAnswer(response)

      expectTexts([NO_INFORMATION])
      expect(screen.queryByRole('list')).not.toBeInTheDocument()
    })
  })

  describe('nearest area', () => {
    it('given the shares of the nearest area, when the section is shown, then a hint above them says so', () => {
      renderAnswer(hamburgHeatingMix(heatingMixOf({ fossilPercent: 100 }, { relation: 'NEAREST' })))

      expectTexts([NEAREST_HINT, INTRO, `${FOSSIL} 100 %`, NOTE, SOURCE])
    })
  })

  describe('states', () => {
    it('given a pending lookup, when the answer arrives, then it replaces "Loading…" in the same live region', () => {
      const { rerender } = render(<HeatingMixSection lookup={{ status: 'loading' }} />)
      const live = section().querySelector<HTMLElement>('[aria-live="polite"]')
      expect(live).toHaveTextContent(LOADING)

      rerender(<HeatingMixSection lookup={{ status: 'answer', response: mixedHeatingResponse }} />)

      expect(within(live!).getByRole('list')).toBeInTheDocument()
      expect(screen.queryByText(LOADING)).not.toBeInTheDocument()
    })

    it('given a failed lookup, when the section is shown, then it only says that the information is unavailable', () => {
      render(<HeatingMixSection lookup={{ status: 'failed' }} />)

      expectTexts([FAILED])
    })

    it('given the section, when it is shown, then its heading names it', () => {
      renderAnswer(mixedHeatingResponse)

      expect(within(section()).getByRole('heading', { level: 2, name: TITLE })).toBeInTheDocument()
    })
  })

  describe('AC6: German', () => {
    const TITLE_DE = 'So wird im Gebiet Ihrer Adresse geheizt'
    const SOURCE_DE = `Quelle: ${HEATING_MIX_ATTRIBUTION}, dl-de/zero-2-0, Datensatz, Daten bearbeitet. Daten abgerufen am 26.12.2026.`

    beforeEach(async () => {
      await act(async () => {
        await i18n.changeLanguage('de')
      })
    })

    it('given all heating types of the nearest area, when the section is shown, then the whole text is German', () => {
      const shares = {
        heatNetworkPercent: 24,
        electricPercent: 9,
        biogenicPercent: 3,
        fossilPercent: 59,
        unknownPercent: 5,
      }
      renderAnswer(hamburgHeatingMix(heatingMixOf(shares, { relation: 'NEAREST' })))

      expectTexts(
        [
          'Ihre Adresse liegt in keinem Gebiet dieser Daten. Angezeigt werden die Werte des nächstgelegenen Gebiets.',
          'Anteil der Gebäude nach Art der Heizung:',
          'Erdgas, Heizöl oder Kohle 59 %',
          'Wärmenetz 24 %',
          'Strom, zum Beispiel Wärmepumpe oder Nachtspeicherheizung 9 %',
          'Holz, Pellets oder Biomethan 3 %',
          'Heizung nicht bekannt 5 %',
          'Die Werte beschreiben den Bestand im ganzen Gebiet, nicht Ihr Gebäude und nicht den Wärmeplan. ' +
            'Sie stammen überwiegend aus dem Zensus 2022. Seitdem kann sich etwas geändert haben.',
          SOURCE_DE,
        ],
        TITLE_DE,
      )
    })

    it.each<{ name: string; response: BuildingCheckLookupResponse; expected: string[] }>([
      {
        name: 'an unknown share of 100 %',
        response: hamburgHeatingMix(heatingMixOf({ unknownPercent: 100 })),
        expected: ['Für dieses Gebiet ist in den Daten nicht bekannt, wie die Gebäude heizen.', SOURCE_DE],
      },
      {
        name: 'no heating mix',
        response: hamburgHeatingMix(noHeatingMix),
        expected: ['Dazu liegen keine Informationen vor.'],
      },
    ])('given $name, when the section is shown, then the text is German', ({ response, expected }) => {
      renderAnswer(response)

      expectTexts(expected, TITLE_DE)
    })

    it('given a failed lookup, when the section is shown, then the error is German', () => {
      render(<HeatingMixSection lookup={{ status: 'failed' }} />)

      expectTexts(
        ['Die Angaben zur heutigen Heizung sind derzeit nicht verfügbar. Bitte versuchen Sie es später erneut.'],
        TITLE_DE,
      )
    })
  })
})

function fillWidth(row: HTMLElement): string | undefined {
  return row.querySelector<HTMLElement>('.heating-mix__bar .heating-mix__fill')?.style.width
}
