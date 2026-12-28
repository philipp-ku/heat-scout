import { act, render, screen } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import type { HeatPumpHint as Hint } from '../api/types.ts'
import { i18n } from '../i18n/i18n.ts'
import type { HeatPumpHintLevel, HeatPumpHintReason } from '../test/buildingCheckFixtures.ts'
import type { HeatNetworkOption } from './heatNetworkOption.ts'
import { HeatPumpHint } from './HeatPumpHint.tsx'

type Language = 'en' | 'de'
type Texts = Readonly<Record<Language, string>>

// The records name every value of the API, so a new value without a test breaks the type check.
const LEVEL_TEXTS: Readonly<Record<HeatPumpHintLevel, Texts>> = {
  GOOD_CONDITIONS: { en: 'Good conditions', de: 'Gute Voraussetzungen' },
  POSSIBLE: { en: 'Possible, needs a closer look', de: 'Möglich, genauere Prüfung nötig' },
  MORE_COMPLEX: { en: 'Possible, but usually more complex', de: 'Möglich, aber meist aufwendiger' },
}

const NO_LEVEL: Texts = { en: 'No assessment possible', de: 'Keine Einschätzung möglich' }

interface ReasonCase {
  /** The level that the API sends with the reason (R-013). */
  readonly level?: HeatPumpHintLevel
  readonly texts: Texts
}

const REASONS: Readonly<Record<HeatPumpHintReason, ReasonCase>> = {
  HOUSES_FROM_1979: {
    level: 'GOOD_CONDITIONS',
    texts: {
      en: 'Mostly single-family or terraced houses, built from 1979 on: a heat pump is usually a realistic option here.',
      de:
        'Überwiegend Einfamilien- oder Reihenhäuser, ab 1979 gebaut: ' +
        'Eine Wärmepumpe ist hier meist eine realistische Möglichkeit.',
    },
  },
  HOUSES_OLDER_OR_MIXED_AGE: {
    level: 'GOOD_CONDITIONS',
    texts: {
      en:
        'Mostly single-family or terraced houses, built before 1979 or in various years: a heat pump is usually a ' +
        'realistic option here. Have the radiators and the flow temperature checked first.',
      de:
        'Überwiegend Einfamilien- oder Reihenhäuser, vor 1979 oder in verschiedenen Jahren gebaut: ' +
        'Eine Wärmepumpe ist hier meist eine realistische Möglichkeit. ' +
        'Heizkörper und Vorlauftemperatur sollten zuerst geprüft werden.',
    },
  },
  APARTMENTS_FROM_1979: {
    level: 'POSSIBLE',
    texts: {
      en: 'Mostly apartment buildings, built from 1979 on: a heat pump is possible, but the building needs a closer look.',
      de:
        'Überwiegend Mehrfamilienhäuser, ab 1979 gebaut: ' +
        'Eine Wärmepumpe ist möglich, das Gebäude muss aber genauer geprüft werden.',
    },
  },
  APARTMENTS_OLDER_OR_MIXED_AGE: {
    level: 'MORE_COMPLEX',
    texts: {
      en:
        'Mostly apartment buildings, built before 1979 or in various years: a heat pump is possible, but usually ' +
        'needs more planning. Have the individual case checked.',
      de:
        'Überwiegend Mehrfamilienhäuser, vor 1979 oder in verschiedenen Jahren gebaut: ' +
        'Eine Wärmepumpe ist möglich, braucht aber meist mehr Planung. Der Einzelfall sollte geprüft werden.',
    },
  },
  NON_RESIDENTIAL_BUILDINGS: {
    texts: {
      en: 'Most buildings here are non-residential. These data do not support an assessment for them.',
      de:
        'Hier stehen überwiegend Gebäude, die nicht zum Wohnen dienen. ' +
        'Für sie lässt sich aus diesen Daten keine Einschätzung ableiten.',
    },
  },
  BUILDING_TYPE_UNKNOWN: {
    texts: {
      en: 'The building type is not known. No assessment is possible without it.',
      de: 'Der Gebäudetyp ist nicht bekannt. Ohne ihn ist keine Einschätzung möglich.',
    },
  },
  BUILDING_AGE_UNKNOWN: {
    texts: {
      en: 'The construction period of the residential buildings is not known. No assessment is possible without it.',
      de: 'Das Baujahr der Wohngebäude ist nicht bekannt. Ohne diese Angabe ist keine Einschätzung möglich.',
    },
  },
}

const TITLE: Texts = { en: 'Assessment for a heat pump', de: 'Einschätzung für eine Wärmepumpe' }
const NOT_UNSUITABLE: Texts = {
  en: 'This does not mean that a heat pump is unsuitable.',
  de: 'Das heißt nicht, dass eine Wärmepumpe ungeeignet ist.',
}
const NETWORK: Readonly<Record<HeatNetworkOption, Texts>> = {
  existing: {
    en: 'A connection to the existing heat network may also be an alternative.',
    de: 'Auch ein Anschluss an das vorhandene Wärmenetz kann eine Alternative sein.',
  },
  planned: {
    en: 'A connection to the planned heat network may also be an alternative.',
    de: 'Auch ein Anschluss an das geplante Wärmenetz kann eine Alternative sein.',
  },
}
const ORIENTATION: Texts = {
  en:
    'This assessment is for orientation and is not advice. ' +
    'MyHeatPlan derives it from building type and construction period with its own rules.',
  de:
    'Diese Einschätzung dient der Orientierung und ist keine Beratung. ' +
    'MyHeatPlan leitet sie nach eigenen Regeln aus Gebäudetyp und Baujahr ab.',
}

const HEAT_NETWORKS = ['existing', 'planned', undefined] as const
const ENUM_VALUE = /[A-Z]+_[A-Z0-9]+|\bPOSSIBLE\b/

interface HintCase {
  readonly hint: Hint
  readonly texts: Texts
}

const HINT_CASES: HintCase[] = (Object.keys(REASONS) as HeatPumpHintReason[]).map((reason) => {
  const { level, texts } = REASONS[reason]
  return { hint: level ? { level, reason } : { reason }, texts }
})
const LEVEL_CASES = HINT_CASES.flatMap(({ hint, texts }) => (hint.level ? [{ hint, level: hint.level, texts }] : []))
const NO_LEVEL_CASES = HINT_CASES.filter(({ hint }) => hint.level === undefined)

function renderHint(hint: Hint, heatNetwork?: HeatNetworkOption): HTMLElement {
  return render(<HeatPumpHint hint={hint} heatNetwork={heatNetwork} />).container
}

/** The heading and all paragraphs in the order in which they are read. */
function shownTexts(container: HTMLElement): string[] {
  return [...container.querySelectorAll('h3, p')].map((element) =>
    (element.textContent ?? '').replace(/\s+/g, ' ').trim(),
  )
}

describe('HeatPumpHint', () => {
  afterEach(async () => {
    await act(async () => {
      await i18n.changeLanguage('en')
    })
  })

  describe.each<{ language: Language }>([{ language: 'en' }, { language: 'de' }])('AC6: texts in $language', ({ language }) => {
    beforeEach(async () => {
      await act(async () => {
        await i18n.changeLanguage(language)
      })
    })

    it.each(LEVEL_CASES)('AC1, AC3: given $hint.reason, when the hint is shown, then level, reason and the mark as orientation follow each other', ({ hint, level, texts }) => {
      const container = renderHint(hint)

      expect(shownTexts(container)).toEqual([
        TITLE[language],
        LEVEL_TEXTS[level][language],
        texts[language],
        ORIENTATION[language],
      ])
      expect(container).not.toHaveTextContent(ENUM_VALUE)
    })

    it.each(NO_LEVEL_CASES)('AC4: given $hint.reason without a level, when the hint is shown, then it says why and that this does not mean unsuitable', ({ hint, texts }) => {
      const container = renderHint(hint)

      expect(shownTexts(container)).toEqual([
        TITLE[language],
        NO_LEVEL[language],
        `${texts[language]} ${NOT_UNSUITABLE[language]}`,
      ])
      expect(container).not.toHaveTextContent(ENUM_VALUE)
    })

    it.each(['existing', 'planned'] as const)('AC7: given a level and a heat network that is %s, when the hint is shown, then the network is named as an alternative after the reason', (heatNetwork) => {
      const container = renderHint({ level: 'POSSIBLE', reason: 'APARTMENTS_FROM_1979' }, heatNetwork)

      expect(shownTexts(container)).toEqual([
        TITLE[language],
        LEVEL_TEXTS.POSSIBLE[language],
        REASONS.APARTMENTS_FROM_1979.texts[language],
        NETWORK[heatNetwork][language],
        ORIENTATION[language],
      ])
    })
  })

  it.each(LEVEL_CASES)('AC7: given $hint.reason, when the heat network differs, then the level stays the same', ({ hint, level }) => {
    const levels = HEAT_NETWORKS.map((heatNetwork) => shownTexts(renderHint(hint, heatNetwork))[1])

    expect(levels).toEqual(HEAT_NETWORKS.map(() => LEVEL_TEXTS[level].en))
  })

  it.each(NO_LEVEL_CASES)('AC7: given $hint.reason without a level, when there is a heat network, then it is not named', ({ hint, texts }) => {
    const expected = [TITLE.en, NO_LEVEL.en, `${texts.en} ${NOT_UNSUITABLE.en}`]

    for (const heatNetwork of HEAT_NETWORKS) {
      expect(shownTexts(renderHint(hint, heatNetwork))).toEqual(expected)
    }
  })

  describe('AC5: readable without colours', () => {
    it.each(HINT_CASES)('given $hint.reason, when the hint is shown, then its heading names it and the level is emphasised text without icon or colour of its own', ({ hint }) => {
      const container = renderHint(hint)

      expect(screen.getByRole('heading', { level: 3, name: TITLE.en })).toHaveClass('fact__title')
      const level = screen.getByText(hint.level ? LEVEL_TEXTS[hint.level].en : NO_LEVEL.en)
      expect(level.tagName).toBe('STRONG')
      expect(level).not.toHaveAttribute('class')
      expect(container.querySelectorAll('svg, img, [style], [aria-hidden]')).toHaveLength(0)
    })
  })

  it('AC3: given a level, when the hint is shown, then the mark as orientation has the style of a note', () => {
    renderHint({ level: 'GOOD_CONDITIONS', reason: 'HOUSES_FROM_1979' })

    expect(screen.getByText(ORIENTATION.en)).toHaveClass('result-panel__note')
  })
})
