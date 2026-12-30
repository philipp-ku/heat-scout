import { act, render, screen, within } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import type { RoofSideGroup } from '../api/types.ts'
import { i18n } from '../i18n/i18n.ts'
import { nineRoofSides, severalRoofSides } from '../test/buildingCheckFixtures.ts'
import { plainText } from '../test/shownTexts.ts'
import { RoofSides } from './RoofSides.tsx'

const EAST: RoofSideGroup = {
  direction: 'EAST',
  slopeFromDegrees: 28,
  slopeToDegrees: 28,
  powerSharePercent: 100,
  rating: 'GOOD',
}
const FLAT: RoofSideGroup = { slopeFromDegrees: 0, slopeToDegrees: 5, powerSharePercent: 100 }

const TEXTS = {
  en: {
    heading: 'Roof sides',
    east: 'East, 28° slope: good',
    flat: 'Flat, modules can be aligned',
    several: [
      'East, 28° to 35° slope: good (64 % of the power)',
      'South, 46° slope: very good (36 % of the power)',
      'Flat, modules can be aligned (less than 1 % of the power)',
    ],
    nine: [
      'South-east, 12° to 47° slope: very good (31 % of the power)',
      'South-west, 11° to 45° slope: very good (22 % of the power)',
      'Flat, modules can be aligned (15 % of the power)',
      'South, 35° slope: very good (12 % of the power)',
      'East, 28° to 38° slope: good (9 % of the power)',
      'West, 27° slope: good (6 % of the power)',
      'North-east, 14° to 21° slope: less good (3 % of the power)',
      'North-west, 13° to 19° slope: less good (2 % of the power)',
      'North, 10° slope: less good (less than 1 % of the power)',
    ],
    withoutRating: ['East, 28° to 35° slope (64 % of the power)', 'East, 28° slope'],
    nonBreaking: '64\u00a0% of the power',
  },
  de: {
    heading: 'Dachseiten',
    east: 'Ost, 28° geneigt: günstig',
    flat: 'Flach, Module lassen sich ausrichten',
    several: [
      'Ost, 28° bis 35° geneigt: günstig (64 % der Leistung)',
      'Süd, 46° geneigt: sehr günstig (36 % der Leistung)',
      'Flach, Module lassen sich ausrichten (weniger als 1 % der Leistung)',
    ],
    nine: [
      'Südost, 12° bis 47° geneigt: sehr günstig (31 % der Leistung)',
      'Südwest, 11° bis 45° geneigt: sehr günstig (22 % der Leistung)',
      'Flach, Module lassen sich ausrichten (15 % der Leistung)',
      'Süd, 35° geneigt: sehr günstig (12 % der Leistung)',
      'Ost, 28° bis 38° geneigt: günstig (9 % der Leistung)',
      'West, 27° geneigt: günstig (6 % der Leistung)',
      'Nordost, 14° bis 21° geneigt: weniger günstig (3 % der Leistung)',
      'Nordwest, 13° bis 19° geneigt: weniger günstig (2 % der Leistung)',
      'Nord, 10° geneigt: weniger günstig (weniger als 1 % der Leistung)',
    ],
    withoutRating: ['Ost, 28° bis 35° geneigt (64 % der Leistung)', 'Ost, 28° geneigt'],
    nonBreaking: '64\u00a0% der Leistung',
  },
} as const

function entries(): string[] {
  return within(screen.getByRole('list')).getAllByRole('listitem').map(plainText)
}

// The criteria numbers are those of #193.
describe('RoofSides (US-308)', () => {
  afterEach(async () => {
    await act(async () => {
      await i18n.changeLanguage('en')
    })
  })

  describe.each(['en', 'de'] as const)('given the language %s', (language) => {
    const texts = TEXTS[language]

    beforeEach(async () => {
      await act(async () => {
        await i18n.changeLanguage(language)
      })
    })

    it.each([
      { name: 'several groups', groups: severalRoofSides, expected: texts.several },
      { name: 'every direction and a flat group', groups: nineRoofSides, expected: texts.nine },
    ])('AC1 and AC3: given $name, when shown, then each has direction, slope, rating and share in the order of the API, and the flat one no direction', ({ groups, expected }) => {
      render(<RoofSides groups={groups} />)

      expect(screen.getByRole('heading', { level: 3, name: texts.heading })).toBeInTheDocument()
      expect(entries()).toEqual(expected)
    })

    it.each([
      { name: 'one group with a direction', group: EAST, expected: texts.east },
      { name: 'only flat sides', group: FLAT, expected: texts.flat },
    ])('AC1 and AC3: given $name, when shown, then the share of the whole power is left out', ({ group, expected }) => {
      render(<RoofSides groups={[group]} />)

      expect(entries()).toEqual([expected])
    })

    it('given a rating of a newer backend, when shown, then the group is listed without a rating', () => {
      const rating = 'RATING_OF_A_NEWER_BACKEND' as string as RoofSideGroup['rating']
      const [first, ...others] = severalRoofSides
      const { unmount } = render(<RoofSides groups={[{ ...first, rating }, ...others]} />)
      expect(entries()).toEqual([texts.withoutRating[0], ...texts.several.slice(1)])
      unmount()

      render(<RoofSides groups={[{ ...EAST, rating }]} />)
      expect(entries()).toEqual([texts.withoutRating[1]])
    })

    it('given a share, when shown, then number and percent sign stay together', () => {
      render(<RoofSides groups={severalRoofSides} />)

      expect(screen.getByRole('list').textContent).toContain(texts.nonBreaking)
    })
  })

  it('given one direction of a newer backend among several groups, when shown, then there is no list at all', () => {
    const direction = 'DIRECTION_OF_A_NEWER_BACKEND' as string as RoofSideGroup['direction']
    const { container, rerender } = render(<RoofSides groups={severalRoofSides} />)
    expect(entries()).toHaveLength(3)

    rerender(<RoofSides groups={[...severalRoofSides, { ...EAST, direction }]} />)

    expect(container).toBeEmptyDOMElement()
  })
})
