import { act, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import type { BuildingCheckLookupResponse, SolarPotential } from '../api/types.ts'
import { i18n } from '../i18n/i18n.ts'
import {
  berlinBuildingCheckResponse,
  berlinSolar,
  HAMBURG_SOLAR_ATTRIBUTION,
  HAMBURG_SOLAR_CALCULATOR_URL,
  hamburgSolar,
  hamburgSolarPotentialOf,
  hamburgSolarWithNote,
  noSolarPotential,
  noSuitableHamburgRoof,
  noSuitableRoof,
  SOLAR_ATTRIBUTION,
  SOLAR_CALCULATOR_URL,
  solarPotentialOf,
  solarSource,
} from '../test/buildingCheckFixtures.ts'
import { SolarSection } from './SolarSection.tsx'

type Language = 'en' | 'de'

const TEXTS = {
  en: {
    title: 'Solar power from the roof',
    power: (power: string) => `Up to ${power} kWp possible`,
    area: (area: string) =>
      `Suitable roof area according to the city: about ${area} m². ` +
      'kWp (kilowatt peak) is the maximum output of the system in full sun.',
    powerUnit: 'kWp (kilowatt peak) is the maximum output of the system in full sun.',
    building:
      'The value is for the whole building, even if it has several house numbers. ' +
      'Garages and outbuildings are not included.',
    noSuitableRoof: 'The data show no suitable roof area for this building.',
    noInformation:
      'No information is available for your address, for example because no building can be assigned to it with certainty.',
    monument:
      'The data mark the building as a monument. Check a solar installation with the monument authority first.',
    estimate: 'This is a calculated estimate. It does not replace advice or an inspection of the roof.',
    link: 'Continue in the solar calculator of the city of Berlin',
    source: `Source: ${SOLAR_ATTRIBUTION}, dl-de/zero-2-0, Dataset, data modified. Data retrieved on 25 December 2026.`,
    hamburgLink: 'Continue in the solar calculator of the city of Hamburg',
    hamburgSource: `Source: ${HAMBURG_SOLAR_ATTRIBUTION}, dl-de/by-2-0, Dataset, data modified. Data retrieved on 26 December 2026.`,
    noteLink: 'Note',
    note:
      'The city states a roof area for this building that does not match the possible power. ' +
      'We therefore do not show the area. The power in kWp is as stated in the data of the city.',
    loading: 'Loading…',
    failed: 'The information on the solar potential is currently unavailable. Please try again later.',
  },
  de: {
    title: 'Solarstrom vom Dach',
    power: (power: string) => `Bis zu ${power} kWp möglich`,
    area: (area: string) =>
      `Geeignete Dachfläche laut Stadt: rund ${area} m². ` +
      'kWp (Kilowatt-Peak) ist die höchste Leistung der Anlage bei voller Sonne.',
    powerUnit: 'kWp (Kilowatt-Peak) ist die höchste Leistung der Anlage bei voller Sonne.',
    building:
      'Der Wert gilt für das ganze Gebäude, auch wenn es mehrere Hausnummern hat. ' +
      'Garagen und Nebengebäude sind nicht enthalten.',
    noSuitableRoof: 'Die Daten nennen für dieses Gebäude keine geeignete Dachfläche.',
    noInformation:
      'Zu Ihrer Adresse liegen keine Informationen vor, zum Beispiel weil sich kein Gebäude sicher zuordnen lässt.',
    monument:
      'In den Daten ist das Gebäude als Denkmal gekennzeichnet. Klären Sie eine Solaranlage vorab mit der Denkmalbehörde.',
    estimate: 'Das ist eine berechnete Schätzung. Sie ersetzt keine Beratung und keine Prüfung des Dachs.',
    link: 'Im Solarrechner der Stadt Berlin weiterrechnen',
    source: `Quelle: ${SOLAR_ATTRIBUTION}, dl-de/zero-2-0, Datensatz, Daten bearbeitet. Daten abgerufen am 25.12.2026.`,
    hamburgLink: 'Im Solarrechner der Stadt Hamburg weiterrechnen',
    hamburgSource: `Quelle: ${HAMBURG_SOLAR_ATTRIBUTION}, dl-de/by-2-0, Datensatz, Daten bearbeitet. Daten abgerufen am 26.12.2026.`,
    noteLink: 'Hinweis',
    note:
      'Die Stadt nennt für dieses Gebäude eine Dachfläche, die nicht zur möglichen Leistung passt. ' +
      'Deshalb zeigen wir die Fläche nicht an. Die Leistung in kWp steht so in den Daten der Stadt.',
    loading: 'Wird geladen …',
    failed: 'Die Angaben zum Solarpotenzial sind derzeit nicht verfügbar. Bitte versuchen Sie es später erneut.',
  },
} as const

const NUMBERS = [
  { power: 4.8, area: 33.6, en: ['4.8', '34'], de: ['4,8', '34'] },
  { power: 12, area: 82.4, en: ['12', '82'], de: ['12', '82'] },
  { power: 1234.56, area: 8765.4, en: ['1,234.6', '8,765'], de: ['1.234,6', '8.765'] },
] as const

const DATASET_URL =
  'https://gdi.berlin.de/geonetwork/srv/ger/catalog.search#/metadata/d721672d-e309-4fcf-8159-92e405637d1a'

function section(language: Language = 'en'): HTMLElement {
  return screen.getByRole('region', { name: TEXTS[language].title })
}

/** The complete visible text below the heading in reading order, independent of the elements that hold it. */
function shownText(language: Language = 'en'): string {
  const copy = section(language).cloneNode(true) as HTMLElement
  for (const notShown of copy.querySelectorAll('h2, [hidden]')) {
    notShown.remove()
  }
  for (const block of copy.querySelectorAll('h3, p, div, li, button')) {
    block.append(' ')
  }
  return (copy.textContent ?? '').replace(/\s+/g, ' ').trim()
}

function calculatorLink(): HTMLElement | null {
  return within(section()).queryByRole('link', { name: TEXTS.en.link })
}

function renderAnswer(response: BuildingCheckLookupResponse) {
  return render(<SolarSection city={response.city} lookup={{ status: 'answer', response }} />)
}

function renderPotential(solarPotential: SolarPotential) {
  return renderAnswer(berlinSolar(solarPotential))
}

function renderHamburgPotential(solarPotential: SolarPotential) {
  return renderAnswer(hamburgSolar(solarPotential))
}

function noteButton(language: Language = 'en'): HTMLElement {
  return within(section(language)).getByRole('button', { name: TEXTS[language].noteLink })
}

function expectNoteOpen(language: Language = 'en'): void {
  expect(noteButton(language)).toHaveAttribute('aria-expanded', 'true')
  expect(within(section(language)).getByText(TEXTS[language].note)).toBeVisible()
}

function expectNoteClosed(language: Language = 'en'): void {
  expect(noteButton(language)).toHaveAttribute('aria-expanded', 'false')
  expect(shownText(language)).not.toContain(TEXTS[language].note)
}

describe('SolarSection', () => {
  afterEach(async () => {
    await act(async () => {
      await i18n.changeLanguage('en')
    })
  })

  // The criteria numbers are those of #141. AC8: the texts are checked in both languages.
  describe.each(['en', 'de'] as const)('given the language %s', (language) => {
    const texts = TEXTS[language]

    beforeEach(async () => {
      await act(async () => {
        await i18n.changeLanguage(language)
      })
    })

    it.each(NUMBERS)('AC1 and AC5: given $power kWp and $area m², when the section is shown, then it has power, area, building, estimate, link and source, with the numbers of the language', ({ power, area, ...expected }) => {
      renderPotential(solarPotentialOf(power, area))

      const [shownPower, shownArea] = expected[language]
      expect(shownText(language)).toBe(
        [texts.power(shownPower), texts.area(shownArea), texts.building, texts.estimate, texts.link, texts.source].join(' '),
      )
    })

    it('given a potential, when the section is shown, then exactly the power is emphasised', () => {
      renderPotential(solarPotentialOf(4.8, 33.6))

      const emphasised = [...section(language).querySelectorAll('strong')].map((element) =>
        element.textContent?.replace(/\s+/g, ' ').trim(),
      )
      expect(emphasised).toEqual([texts.power(language === 'de' ? '4,8' : '4.8')])
    })

    it('AC4: given a monument with a potential, when the section is shown, then the monument authority is named before the estimate', () => {
      renderPotential(solarPotentialOf(12, 82.4, { monument: true }))

      expect(shownText(language)).toBe(
        [
          texts.power('12'),
          texts.area('82'),
          texts.building,
          texts.monument,
          texts.estimate,
          texts.link,
          texts.source,
        ].join(' '),
      )
    })

    it('AC2: given no suitable roof area, when the section is shown, then it says so, without any number and without the link', () => {
      renderPotential(noSuitableRoof)

      expect(shownText(language)).toBe([texts.noSuitableRoof, texts.estimate, texts.source].join(' '))
    })

    it('AC4: given a monument without a suitable roof area, when the section is shown, then the monument authority is named, too', () => {
      renderPotential({ ...noSuitableRoof, monument: true })

      expect(shownText(language)).toBe([texts.noSuitableRoof, texts.monument, texts.estimate, texts.source].join(' '))
    })

    it('AC3: given no information, when the section is shown, then it only says so, without a source', () => {
      renderPotential(noSolarPotential)

      expect(shownText(language)).toBe(texts.noInformation)
      expect(within(section(language)).queryByRole('link')).not.toBeInTheDocument()
    })

    it('given a pending lookup, when the section is shown, then it only says that it is loading', () => {
      render(<SolarSection city="BERLIN" lookup={{ status: 'loading' }} />)

      expect(shownText(language)).toBe(texts.loading)
    })

    it('given a failed lookup, when the section is shown, then it only says that the information is unavailable', () => {
      render(<SolarSection city="BERLIN" lookup={{ status: 'failed' }} />)

      expect(shownText(language)).toBe(texts.failed)
    })
  })

  it('AC3: given an answer without the field, when the section is shown, then it says that no information is available', () => {
    renderAnswer({ city: 'BERLIN' })

    expect(shownText()).toBe(TEXTS.en.noInformation)
  })

  it.each([
    { name: 'a potential', potential: solarPotentialOf(12, 82.4, { monument: undefined }) },
    { name: 'no suitable roof area', potential: { ...noSuitableRoof, monument: undefined } },
  ])('AC4: given $name and no monument value, when the section is shown, then monuments are not mentioned', ({ potential }) => {
    renderPotential(potential)

    expect(shownText()).toContain(TEXTS.en.estimate)
    expect(shownText()).not.toMatch(/monument/i)
  })

  it('AC1: given a potential, when the section is shown, then the calculator of the city opens in a new tab without access to the app', () => {
    renderPotential(solarPotentialOf(12, 82.4))

    expect(calculatorLink()).toHaveAttribute('href', SOLAR_CALCULATOR_URL)
    expect(calculatorLink()).toHaveAttribute('target', '_blank')
    expect(calculatorLink()).toHaveAttribute('rel', 'noopener noreferrer')
  })

  it('given a potential without a calculator page, when the section is shown, then the rest is shown without the link', () => {
    renderPotential(solarPotentialOf(12, 82.4, { calculatorUrl: undefined }))

    const { power, area, building, estimate, source } = TEXTS.en
    expect(shownText()).toBe([power('12'), area('82'), building, estimate, source].join(' '))
    expect(calculatorLink()).not.toBeInTheDocument()
  })

  it('AC5: given a value with another data date, when the section is shown, then the source has this date and links its dataset', () => {
    renderPotential(solarPotentialOf(12, 82.4, { source: { ...solarSource, dataDate: '2026-11-02' } }))

    expect(shownText()).toContain('Data retrieved on 2 November 2026.')
    expect(within(section()).getByRole('link', { name: 'Dataset' })).toHaveAttribute('href', DATASET_URL)
  })

  it('given a pending lookup, when the answer arrives, then it is shown in the same live region', () => {
    const { rerender } = render(<SolarSection city="BERLIN" lookup={{ status: 'loading' }} />)
    const live = section().querySelector<HTMLElement>('[aria-live="polite"]')
    expect(live).toHaveTextContent(TEXTS.en.loading)

    rerender(<SolarSection city="BERLIN" lookup={{ status: 'answer', response: berlinBuildingCheckResponse }} />)

    expect(live).toHaveTextContent(TEXTS.en.power('12'))
    expect(live).not.toHaveTextContent(TEXTS.en.loading)
  })

  it('given the section, when it is shown, then its heading names it', () => {
    renderAnswer(berlinBuildingCheckResponse)

    expect(within(section()).getByRole('heading', { level: 2, name: TEXTS.en.title })).toBeInTheDocument()
  })

  // The criteria numbers below are those of #147.
  describe('#147: Hamburg', () => {
    describe.each(['en', 'de'] as const)('given the language %s', (language) => {
      const texts = TEXTS[language]

      beforeEach(async () => {
        await act(async () => {
          await i18n.changeLanguage(language)
        })
      })

      it('AC1: given a potential with an area, when the section is shown, then it has the texts of Berlin with the link and the source of Hamburg and no monument sentence', () => {
        renderHamburgPotential(hamburgSolarPotentialOf(4.8, 33.6))

        expect(shownText(language)).toBe(
          [
            texts.power(language === 'de' ? '4,8' : '4.8'),
            texts.area('34'),
            texts.building,
            texts.estimate,
            texts.hamburgLink,
            texts.hamburgSource,
          ].join(' '),
        )
      })

      it('given a potential without an area and without a note, when the section is shown, then only kWp is explained and there is no note', () => {
        renderHamburgPotential(hamburgSolarPotentialOf(12))

        expect(shownText(language)).toBe(
          [
            texts.power('12'),
            texts.powerUnit,
            texts.building,
            texts.estimate,
            texts.hamburgLink,
            texts.hamburgSource,
          ].join(' '),
        )
        expect(within(section(language)).queryByRole('button')).not.toBeInTheDocument()
      })

      it('AC2: given no suitable roof area, when the section is shown, then it has the texts of Berlin without the link', () => {
        renderHamburgPotential(noSuitableHamburgRoof)

        expect(shownText(language)).toBe([texts.noSuitableRoof, texts.estimate, texts.hamburgSource].join(' '))
      })

      it('AC2: given no information, when the section is shown, then it only says so, like in Berlin', () => {
        renderHamburgPotential(noSolarPotential)

        expect(shownText(language)).toBe(texts.noInformation)
      })

      it('AC3: given a note, when the section is shown, then the power is shown without an area, and the closed note link follows the values and precedes the source', () => {
        renderHamburgPotential(hamburgSolarWithNote)

        expectNoteClosed(language)
        const shown = shownText(language)
        const inOrder = [
          texts.power(language === 'de' ? '12,5' : '12.5'),
          texts.powerUnit,
          ` ${texts.noteLink} `,
          texts.hamburgSource,
        ].map((text) => shown.indexOf(text))
        expect(inOrder).not.toContain(-1)
        expect(inOrder).toEqual(inOrder.toSorted((a, b) => a - b))
        expect(shown).not.toContain('m²')
      })

      it('AC4: given a closed note, when its link is clicked twice, then its text opens and closes again', async () => {
        const user = userEvent.setup()
        renderHamburgPotential(hamburgSolarWithNote)

        await user.click(noteButton(language))
        expectNoteOpen(language)

        await user.click(noteButton(language))
        expectNoteClosed(language)
      })
    })

    it.each([
      { name: 'Enter', key: '{Enter}' },
      { name: 'Space', key: ' ' },
    ])('AC4: given a closed note that is reached with the Tab key, when $name is pressed twice, then its text opens and closes again', async ({ key }) => {
      const user = userEvent.setup()
      renderHamburgPotential(hamburgSolarWithNote)
      const button = noteButton()
      for (let presses = 0; presses < 5 && document.activeElement !== button; presses++) {
        await user.tab()
      }
      expect(button).toHaveFocus()

      await user.keyboard(key)
      expectNoteOpen()

      await user.keyboard(key)
      expectNoteClosed()
      expect(noteButton()).toHaveFocus()
    })

    it('AC4: given an opened note, when a screen reader reads its link, then it is a real button that names the element with the text', async () => {
      const user = userEvent.setup()
      renderHamburgPotential(hamburgSolarWithNote)

      await user.click(noteButton())

      expect(noteButton().tagName).toBe('BUTTON')
      expect(noteButton()).toHaveAttribute('type', 'button')
      const controlled = document.getElementById(noteButton().getAttribute('aria-controls') ?? '')
      expect(controlled).toHaveTextContent(TEXTS.en.note)
    })

    it('given a note code of a newer backend, when the section is shown, then there is no note link and the rest is shown', () => {
      const unknownNote = 'NOTE_OF_A_NEWER_BACKEND' as string as SolarPotential['note']
      renderHamburgPotential(hamburgSolarPotentialOf(12, undefined, { note: unknownNote }))

      const { power, powerUnit, building, estimate, hamburgLink, hamburgSource } = TEXTS.en
      expect(shownText()).toBe([power('12'), powerUnit, building, estimate, hamburgLink, hamburgSource].join(' '))
      expect(within(section()).queryByRole('button')).not.toBeInTheDocument()
    })

    it('given a Berlin building without a note, when the section is shown, then there is no note link', () => {
      renderPotential(solarPotentialOf(12, 82.4))

      expect(within(section()).queryByRole('button')).not.toBeInTheDocument()
    })

    it('AC1: given a potential, when the section is shown, then the links lead to the building in the calculator of Hamburg and to its dataset', () => {
      renderHamburgPotential(hamburgSolarPotentialOf(12, 82.4))

      const calculator = within(section()).getByRole('link', { name: TEXTS.en.hamburgLink })
      expect(calculator).toHaveAttribute('href', HAMBURG_SOLAR_CALCULATOR_URL)
      expect(calculator).toHaveAttribute('target', '_blank')
      expect(calculator).toHaveAttribute('rel', 'noopener noreferrer')
      expect(within(section()).getByRole('link', { name: 'Dataset' })).toHaveAttribute(
        'href',
        'https://metaver.de/trefferanzeige?docuuid=57A1D605-A216-4E42-8F2D-BBCF8BF3ADA9',
      )
    })
  })
})
