import { act, render, screen, within } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import type { BuildingCheckLookupResponse, SolarPotential } from '../api/types.ts'
import { i18n } from '../i18n/i18n.ts'
import {
  berlinBuildingCheckResponse,
  berlinSolar,
  noSolarPotential,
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
    loading: 'Loading…',
    failed: 'The information on the solar potential is currently unavailable. Please try again later.',
  },
  de: {
    title: 'Solarstrom vom Dach',
    power: (power: string) => `Bis zu ${power} kWp möglich`,
    area: (area: string) =>
      `Geeignete Dachfläche laut Stadt: rund ${area} m². ` +
      'kWp (Kilowatt-Peak) ist die höchste Leistung der Anlage bei voller Sonne.',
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

/** The complete text below the heading in reading order, independent of the elements that hold it. */
function shownText(language: Language = 'en'): string {
  const copy = section(language).cloneNode(true) as HTMLElement
  copy.querySelector('h2')?.remove()
  for (const block of copy.querySelectorAll('h3, p, div, li')) {
    block.append(' ')
  }
  return (copy.textContent ?? '').replace(/\s+/g, ' ').trim()
}

function calculatorLink(): HTMLElement | null {
  return within(section()).queryByRole('link', { name: TEXTS.en.link })
}

function renderAnswer(response: BuildingCheckLookupResponse) {
  return render(<SolarSection lookup={{ status: 'answer', response }} />)
}

function renderPotential(solarPotential: SolarPotential) {
  return renderAnswer(berlinSolar(solarPotential))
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
      render(<SolarSection lookup={{ status: 'loading' }} />)

      expect(shownText(language)).toBe(texts.loading)
    })

    it('given a failed lookup, when the section is shown, then it only says that the information is unavailable', () => {
      render(<SolarSection lookup={{ status: 'failed' }} />)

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
    const { rerender } = render(<SolarSection lookup={{ status: 'loading' }} />)
    const live = section().querySelector<HTMLElement>('[aria-live="polite"]')
    expect(live).toHaveTextContent(TEXTS.en.loading)

    rerender(<SolarSection lookup={{ status: 'answer', response: berlinBuildingCheckResponse }} />)

    expect(live).toHaveTextContent(TEXTS.en.power('12'))
    expect(live).not.toHaveTextContent(TEXTS.en.loading)
  })

  it('given the section, when it is shown, then its heading names it', () => {
    renderAnswer(berlinBuildingCheckResponse)

    expect(within(section()).getByRole('heading', { level: 2, name: TEXTS.en.title })).toBeInTheDocument()
  })
})
