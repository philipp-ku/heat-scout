import { act, render, screen, within } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import type { BuildingCheckLookupResponse, RoofSideGroup, SolarPotential } from '../api/types.ts'
import { i18n } from '../i18n/i18n.ts'
import {
  berlinBuildingCheckResponse,
  berlinSolar,
  HAMBURG_SOLAR_CALCULATOR_URL,
  hamburgSolar,
  hamburgSolarPotentialOf,
  hamburgSolarWithNote,
  noSolarPotential,
  noSuitableHamburgRoof,
  noSuitableRoof,
  severalRoofSides,
  SOLAR_CALCULATOR_URL,
  solarPotentialOf,
} from '../test/buildingCheckFixtures.ts'
import { plainText, shownTextsOf } from '../test/shownTexts.ts'
import { SolarSection } from './SolarSection.tsx'

type Language = 'en' | 'de'

const TEXTS = {
  en: {
    title: 'Solar power from the roof',
    power: (power: string) => `Up to ${power} kWp possible`,
    noPower: 'Suitable roof area available',
    area: (area: string) => `Suitable roof area: about ${area} m², estimate for the whole building`,
    noArea: 'Estimate for the whole building',
    powerUnit: 'kWp (kilowatt peak) is the maximum output of the system in full sun.',
    building:
      'The value covers all house numbers of the building, but no garages and outbuildings. ' +
      'It does not replace an inspection of the roof.',
    noSuitableRoof: 'The data show no suitable roof area for this building.',
    noInformation:
      'The data have no information for this address, for example because no building can be assigned to it with certainty. A specialist company can answer questions.',
    monument:
      'The data mark the building as a monument. Check a solar installation with the monument authority first.',
    estimate: 'This is a calculated estimate. It does not replace an inspection of the roof.',
    berlinLink: 'Continue in the solar calculator of the city of Berlin',
    hamburgLink: 'Continue in the solar calculator of the city of Hamburg',
    note:
      'The city states a roof area for this building that does not match the possible power. ' +
      'The area is therefore not shown here. The power in kWp is as stated in the data of the city.',
    yearlyYield: (from: string, to: string) =>
      `About ${from} to ${to} kWh of electricity per year if all suitable areas are covered`,
    singleYield: (value: string) => `About ${value} kWh of electricity per year if all suitable areas are covered`,
    roofSides:
      'Roof sides East, 28° to 35° slope: good (64 % of the power) South, 46° slope: very good (36 % of the power) ' +
      'Flat, modules can be aligned (less than 1 % of the power)',
    flatRoof: 'Roof sides Flat, modules can be aligned',
    yieldExplanation:
      'The yield is an estimate with a range of 15 % up and down. ' +
      'It includes shading, but weather and equipment change it.',
    ratingExplanation:
      'The rating compares the yield of a roof side with the best placed roof side in the city: ' +
      'from 90 % very good, from 75 % good. The limits are set by MyHeatPlan.',
    loading: 'Loading…',
    failed: 'The information on the solar potential could not be loaded. Please try again later.',
  },
  de: {
    title: 'Solarstrom vom Dach',
    power: (power: string) => `Bis zu ${power} kWp möglich`,
    noPower: 'Geeignete Dachfläche vorhanden',
    area: (area: string) => `Geeignete Dachfläche: rund ${area} m², Schätzung für das ganze Gebäude`,
    noArea: 'Schätzung für das ganze Gebäude',
    powerUnit: 'kWp (Kilowatt-Peak) ist die höchste Leistung der Anlage bei voller Sonne.',
    building:
      'Der Wert umfasst alle Hausnummern des Gebäudes, aber keine Garagen und Nebengebäude. ' +
      'Er ersetzt keine Prüfung des Dachs.',
    noSuitableRoof: 'Die Daten nennen für dieses Gebäude keine geeignete Dachfläche.',
    noInformation:
      'Zu dieser Adresse enthalten die Daten keine Angabe, zum Beispiel weil sich kein Gebäude sicher zuordnen lässt. Auskunft gibt ein Fachbetrieb.',
    monument:
      'In den Daten ist das Gebäude als Denkmal gekennzeichnet. Eine Solaranlage sollte vorab mit der Denkmalbehörde geklärt werden.',
    estimate: 'Diese berechnete Schätzung ersetzt keine Prüfung des Dachs.',
    berlinLink: 'Im Solarrechner der Stadt Berlin weiterrechnen',
    hamburgLink: 'Im Solarrechner der Stadt Hamburg weiterrechnen',
    note:
      'Die Stadt nennt für dieses Gebäude eine Dachfläche, die nicht zur möglichen Leistung passt. ' +
      'Deshalb wird die Fläche hier nicht angezeigt. Die Leistung in kWp steht so in den Daten der Stadt.',
    yearlyYield: (from: string, to: string) =>
      `Etwa ${from} bis ${to} kWh Strom im Jahr, wenn alle geeigneten Flächen belegt sind`,
    singleYield: (value: string) => `Etwa ${value} kWh Strom im Jahr, wenn alle geeigneten Flächen belegt sind`,
    roofSides:
      'Dachseiten Ost, 28° bis 35° geneigt: günstig (64 % der Leistung) ' +
      'Süd, 46° geneigt: sehr günstig (36 % der Leistung) ' +
      'Flach, Module lassen sich ausrichten (weniger als 1 % der Leistung)',
    flatRoof: 'Dachseiten Flach, Module lassen sich ausrichten',
    yieldExplanation:
      'Der Ertrag ist eine Schätzung mit einer Spanne von 15 % nach oben und unten. ' +
      'Verschattung ist enthalten, aber Wetter und Anlage verändern ihn.',
    ratingExplanation:
      'Die Bewertung vergleicht den Ertrag einer Dachseite mit der am besten gelegenen Dachseite der Stadt: ' +
      'ab 90 % sehr günstig, ab 75 % günstig. Die Grenzen legt MyHeatPlan fest.',
    loading: 'Wird geladen …',
    failed: 'Die Angaben zum Solarpotenzial konnten nicht geladen werden. Bitte später noch einmal versuchen.',
  },
} as const

const NUMBERS = [
  { power: 4.8, area: 33.6, en: ['4.8', '34'], de: ['4,8', '34'] },
  { power: 12, area: 82.4, en: ['12', '82'], de: ['12', '82'] },
  { power: 1234.56, area: 8765.4, en: ['1,234.6', '8,765'], de: ['1.234,6', '8.765'] },
] as const

const YEARLY_YIELD = { fromKilowattHours: 8_000, toKilowattHours: 10_800 }
const FLAT_ROOF: RoofSideGroup[] = [{ slopeFromDegrees: 0, slopeToDegrees: 2, powerSharePercent: 100 }]

function section(language: Language = 'en'): HTMLElement {
  return screen.getByRole('region', { name: TEXTS[language].title })
}

function shown(language: Language = 'en') {
  return shownTextsOf(section(language))
}

/** Text and address of every link, also of those in the closed details. */
function links(): (string | null)[][] {
  return within(section())
    .queryAllByRole('link', { hidden: true })
    .map((link) => [plainText(link), link.getAttribute('href')])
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

// The criteria numbers are those of US-306 (#141), and with #147 those of Hamburg.
describe('SolarSection', () => {
  afterEach(async () => {
    await act(async () => {
      await i18n.changeLanguage('en')
    })
  })

  describe.each(['en', 'de'] as const)('given the language %s (AC8)', (language) => {
    const texts = TEXTS[language]
    const berlinDetails = `${texts.powerUnit} ${texts.building} ${texts.berlinLink}`
    const hamburgDetails = `${texts.powerUnit} ${texts.building} ${texts.hamburgLink}`

    beforeEach(async () => {
      await act(async () => {
        await i18n.changeLanguage(language)
      })
    })

    it.each(NUMBERS)('AC1 and AC5: given $power kWp and $area m², when the section is shown, then power, area and estimate are visible with the numbers of the language, and the details explain them', ({ power, area, ...expected }) => {
      renderPotential(solarPotentialOf(power, area))

      const [shownPower, shownArea] = expected[language]
      expect(shown(language)).toEqual({
        visible: `${texts.power(shownPower)} ${texts.area(shownArea)}`,
        details: berlinDetails,
      })
      expect([...section(language).querySelectorAll('.answer__value')].map(plainText)).toEqual([texts.power(shownPower)])
    })

    it('AC4: given a monument with a potential, when the section is shown, then the monument authority is visible', () => {
      renderPotential(solarPotentialOf(12, 82.4, { monument: true }))

      expect(shown(language)).toEqual({
        visible: `${texts.power('12')} ${texts.area('82')} ${texts.monument}`,
        details: berlinDetails,
      })
    })

    it.each([
      { name: 'an area', suitableAreaSquareMetres: 82.4, limits: texts.area('82') },
      { name: 'neither', suitableAreaSquareMetres: undefined, limits: texts.noArea },
    ])('#170: given a suitable roof without a power and with $name, when the section is shown, then the answer is that there is a suitable area', ({ suitableAreaSquareMetres, limits }) => {
      renderPotential({ ...solarPotentialOf(12, 82.4), peakPowerKilowatts: undefined, suitableAreaSquareMetres })

      expect(shown(language).visible).toBe(`${texts.noPower} ${limits}`)
    })

    it.each([
      { city: 'Berlin', monument: false, response: berlinSolar(noSuitableRoof) },
      { city: 'Berlin', monument: true, response: berlinSolar({ ...noSuitableRoof, monument: true }) },
      { city: 'Hamburg', monument: false, response: hamburgSolar(noSuitableHamburgRoof) },
    ])('AC2, AC4 and #147 AC2: given a $city building without a suitable roof area (monument: $monument), when the section is shown, then everything is visible, without anything to open', ({ monument, response }) => {
      renderAnswer(response)

      expect(shown(language)).toEqual({
        visible: [texts.noSuitableRoof, ...(monument ? [texts.monument] : []), texts.estimate].join(' '),
        details: undefined,
      })
    })

    it.each([
      { city: 'Berlin', response: berlinSolar(noSolarPotential) },
      { city: 'Hamburg', response: hamburgSolar(noSolarPotential) },
    ])('AC3 and #147 AC2: given no information for a $city address, when the section is shown, then it only says so', ({ response }) => {
      renderAnswer(response)

      expect(shown(language)).toEqual({ visible: texts.noInformation, details: undefined })
    })

    it.each(['loading', 'failed'] as const)('given a lookup that is %s, when the section is shown, then it only says so', (status) => {
      render(<SolarSection city="BERLIN" lookup={{ status }} />)

      expect(shown(language)).toEqual({ visible: texts[status], details: undefined })
    })

    it('#147 AC1: given a Hamburg potential with an area, when the section is shown, then it has the texts of Berlin with the link of Hamburg', () => {
      renderHamburgPotential(hamburgSolarPotentialOf(4.8, 33.6))

      expect(shown(language)).toEqual({
        visible: `${texts.power(language === 'de' ? '4,8' : '4.8')} ${texts.area('34')}`,
        details: hamburgDetails,
      })
    })

    it('#147 AC3 and AC4: given a note, when the section is shown, then no area is visible and the details have the note as text', () => {
      renderHamburgPotential(hamburgSolarWithNote)

      expect(shown(language)).toEqual({
        visible: `${texts.power(language === 'de' ? '12,5' : '12.5')} ${texts.noArea}`,
        details: `${texts.powerUnit} ${texts.note} ${texts.building} ${texts.hamburgLink}`,
      })
      expect(section(language).querySelector('button')).toBeNull()
    })

    it('US-308 AC1, AC2 and AC5: given roof sides and a yearly yield, when the section is shown, then the yield stands below the power, the sides are visible and the details explain both', () => {
      renderHamburgPotential(
        hamburgSolarPotentialOf(12, 82.4, { yearlyYield: YEARLY_YIELD, roofSides: severalRoofSides }),
      )

      const [from, to] = language === 'de' ? ['8.000', '10.800'] : ['8,000', '10,800']
      expect(shown(language)).toEqual({
        visible: `${texts.power('12')} ${texts.yearlyYield(from, to)} ${texts.area('82')} ${texts.roofSides}`,
        details: `${texts.powerUnit} ${texts.yieldExplanation} ${texts.ratingExplanation} ${texts.building} ${texts.hamburgLink}`,
      })
      expect(within(section(language)).getByRole('list').closest('details')).toBeNull()
      expect(section(language).textContent).toContain(`${to}\u00a0kWh`)
    })

    it('US-308 AC2 and AC3: given a flat roof and a yield with equal ends, when the section is shown, then there is one number, no direction and no explanation of a rating', () => {
      renderHamburgPotential(
        hamburgSolarPotentialOf(0.4, 2.8, {
          yearlyYield: { fromKilowattHours: 300, toKilowattHours: 300 },
          roofSides: FLAT_ROOF,
        }),
      )

      expect(shown(language)).toEqual({
        visible: `${texts.power(language === 'de' ? '0,4' : '0.4')} ${texts.singleYield('300')} ${texts.area('3')} ${texts.flatRoof}`,
        details: `${texts.powerUnit} ${texts.yieldExplanation} ${texts.building} ${texts.hamburgLink}`,
      })
    })
  })

  it.each<{ name: string; note: SolarPotential['note'] }>([
    { name: 'no note', note: undefined },
    { name: 'a note code of a newer backend', note: 'NOTE_OF_A_NEWER_BACKEND' as string as SolarPotential['note'] },
  ])('#147: given a potential without an area and $name, when the section is shown, then nothing is said about a note', ({ note }) => {
    renderHamburgPotential(hamburgSolarPotentialOf(12, undefined, { note }))

    const { power, noArea, powerUnit, building, hamburgLink } = TEXTS.en
    expect(shown()).toEqual({
      visible: `${power('12')} ${noArea}`,
      details: `${powerUnit} ${building} ${hamburgLink}`,
    })
  })

  it('US-308: given a direction of a newer backend, when the section is shown, then the yield stays, but there is neither a list nor an explanation of the rating', () => {
    const direction = 'DIRECTION_OF_A_NEWER_BACKEND' as string as RoofSideGroup['direction']
    const [first, ...others] = severalRoofSides
    renderHamburgPotential(
      hamburgSolarPotentialOf(12, 82.4, { yearlyYield: YEARLY_YIELD, roofSides: [{ ...first, direction }, ...others] }),
    )

    const { power, yearlyYield, area, powerUnit, yieldExplanation, building, hamburgLink } = TEXTS.en
    expect(shown()).toEqual({
      visible: `${power('12')} ${yearlyYield('8,000', '10,800')} ${area('82')}`,
      details: `${powerUnit} ${yieldExplanation} ${building} ${hamburgLink}`,
    })
  })

  it('AC3: given an answer without the field, when the section is shown, then it says that the data have no information', () => {
    renderAnswer({ city: 'BERLIN' })

    expect(shown()).toEqual({ visible: TEXTS.en.noInformation, details: undefined })
  })

  it.each([
    { name: 'a potential', potential: solarPotentialOf(12, 82.4, { monument: undefined }), text: TEXTS.en.area('82') },
    { name: 'no suitable roof area', potential: { ...noSuitableRoof, monument: undefined }, text: TEXTS.en.estimate },
  ])('AC4: given $name and no monument value, when the section is shown, then monuments are not mentioned', ({ potential, text }) => {
    renderPotential(potential)

    expect(shown().visible).toContain(text)
    expect(section()).not.toHaveTextContent(/monument/i)
  })

  it.each([
    {
      city: 'Berlin',
      response: berlinSolar(solarPotentialOf(12, 82.4)),
      expected: [TEXTS.en.berlinLink, SOLAR_CALCULATOR_URL],
    },
    {
      city: 'Hamburg',
      response: hamburgSolar(hamburgSolarPotentialOf(12, 82.4)),
      expected: [TEXTS.en.hamburgLink, HAMBURG_SOLAR_CALCULATOR_URL],
    },
  ])('AC1 and #147 AC1: given a potential in $city, when the section is shown, then its calculator opens in a new tab without access to the app', ({ response, expected }) => {
    renderAnswer(response)

    expect(links()).toEqual([expected])
    const [link] = within(section()).getAllByRole('link', { hidden: true })
    expect(link).toHaveAttribute('target', '_blank')
    expect(link).toHaveAttribute('rel', 'noopener noreferrer')
  })

  it('given a potential without a calculator page, when the section is shown, then the rest is shown without the link', () => {
    renderPotential(solarPotentialOf(12, 82.4, { calculatorUrl: undefined }))

    expect(shown().details).toBe(`${TEXTS.en.powerUnit} ${TEXTS.en.building}`)
    expect(links()).toEqual([])
  })

  it('given a potential, when the section is shown, then numbers and units stay together', () => {
    renderPotential(solarPotentialOf(12, 82.4))

    expect(section().textContent).toContain('12\u00a0kWp')
    expect(section().textContent).toContain('82\u00a0m²')
  })

  it('given a pending lookup, when the answer arrives, then it is shown in the same live region', () => {
    const { rerender } = render(<SolarSection city="BERLIN" lookup={{ status: 'loading' }} />)
    const live = section().querySelector<HTMLElement>('[aria-live="polite"]')
    expect(live).toHaveTextContent(TEXTS.en.loading)

    rerender(<SolarSection city="BERLIN" lookup={{ status: 'answer', response: berlinBuildingCheckResponse }} />)

    expect(live).toHaveTextContent(TEXTS.en.power('12'))
    expect(live).not.toHaveTextContent(TEXTS.en.loading)
  })

  it('#170: given the section, when it is shown, then its heading has the icon of solar power and stands outside of the row that opens', () => {
    renderAnswer(berlinBuildingCheckResponse)

    const heading = within(section()).getByRole('heading', { level: 2, name: TEXTS.en.title })
    expect(heading.querySelector('.section-icon')).toHaveAttribute('data-icon', 'solar')
    expect(heading.closest('details')).toBeNull()
  })
})
