import { afterEach, describe, expect, it } from 'vitest'
import type { LookedUpArea, SupplyStatement } from '../api/types.ts'
import { i18n, initI18n } from '../i18n/i18n.ts'
import {
  berlinAreaOf,
  berlinAreaWithUncoveredYear,
  berlinPlannedArea,
  constantBerlinArea,
  hamburgAreaOf,
  rathausmarktArea,
  type StatementFields,
  unterDenLindenArea,
} from '../test/lookupFixtures.ts'
import type { TextPart } from './statementText.ts'
import { summaryOf } from './summary.ts'

type Qualifier = NonNullable<SupplyStatement['qualifier']>
type NetworkKind = NonNullable<SupplyStatement['networkKind']>

const QUALIFIERS: readonly Qualifier[] = [
  'HIGH_SUITABILITY',
  'SUITABILITY_GIVEN',
  'OWN_INITIATIVE_REQUIRED',
  'EQUALLY_SUITED_FOR_DECENTRALISED',
]
const NETWORK_KINDS: readonly NetworkKind[] = ['DISTRICT_HEATING_EXTENSION', 'NEW_HEAT_NETWORK']

const EXISTING: StatementFields = { category: 'HEAT_NETWORK_EXISTING' }
const PLANNED: StatementFields = { category: 'HEAT_NETWORK_PLANNED' }
const POSSIBLE: StatementFields = { category: 'HEAT_NETWORK_POSSIBLE' }
const DECENTRALISED: StatementFields = { category: 'DECENTRALISED' }
const NO_DEMAND: StatementFields = { category: 'NO_RELEVANT_HEAT_DEMAND' }
const NO_INFORMATION: StatementFields = { category: 'NO_INFORMATION' }
const UNKNOWN: StatementFields = { category: 'UNKNOWN' }
const HIGH_SUITABILITY: StatementFields = { ...POSSIBLE, qualifier: 'HIGH_SUITABILITY' }

const VALIDITY = { key: 'summary.note.validity', params: { from: 2025, until: 2045 } }
const CONNECTION = { key: 'summary.note.connection' }
const HAMBURG_TARGET = { key: 'summary.note.hamburgTarget', params: { year: 2040 } }

/** A Berlin area that is a review area until 2030 and has the given value from 2035 on. */
function changedIn2035To(fields: StatementFields): LookedUpArea {
  return berlinAreaOf(HIGH_SUITABILITY, HIGH_SUITABILITY, fields, fields, fields)
}

// The cast only lets the tests pass keys and parameters generically.
function translate(parts: readonly TextPart[]): string {
  const t = i18n.t as unknown as (key: string, params?: object) => string
  return parts.map((part) => t(part.key, part.params)).join(' ')
}

describe('summaryOf', () => {
  describe('lead', () => {
    it.each([
      { city: 'BERLIN', area: unterDenLindenArea },
      { city: 'HAMBURG', area: rathausmarktArea },
    ])('given an existing network in $city (AC4), when summarised, then the lead is the text of that city without a year', ({ city, area }) => {
      expect(summaryOf(area).lead).toEqual([{ key: `summary.lead.existing.${city}` }])
    })

    it.each(NETWORK_KINDS)('given an existing network with network kind %s, when summarised, then the lead is still the text for an existing network', (networkKind) => {
      expect(summaryOf(constantBerlinArea({ ...EXISTING, networkKind })).lead).toEqual([
        { key: 'summary.lead.existing.BERLIN' },
      ])
    })

    it.each(NETWORK_KINDS)('given a planned network with network kind %s, when summarised, then the lead names that kind', (networkKind) => {
      expect(summaryOf(constantBerlinArea({ ...PLANNED, networkKind })).lead).toEqual([
        { key: `summary.lead.planned.${networkKind}` },
      ])
    })

    it('given a planned network without network kind and period, when summarised, then the lead only says that a network is planned', () => {
      expect(summaryOf(constantBerlinArea(PLANNED)).lead).toEqual([{ key: 'summary.lead.planned.unspecified' }])
    })

    it.each([
      { period: { from: 2030, until: 2035 }, key: 'between' },
      { period: { from: 2030 }, key: 'from' },
      { period: { until: 2030 }, key: 'until' },
    ])('given a planned network with the period $period (AC3), when summarised, then the lead names the period after the plan', ({ period, key }) => {
      expect(summaryOf(constantBerlinArea({ ...PLANNED, expectedPeriod: period })).lead).toEqual([
        { key: 'summary.lead.planned.unspecified' },
        { key: `summary.lead.period.${key}`, params: period },
      ])
    })

    it('given a planned network with network kind and period, when summarised, then the lead gives the kind and then the period', () => {
      const area = hamburgAreaOf({
        ...PLANNED,
        networkKind: 'DISTRICT_HEATING_EXTENSION',
        expectedPeriod: { from: 2030 },
      })

      expect(summaryOf(area).lead).toEqual([
        { key: 'summary.lead.planned.DISTRICT_HEATING_EXTENSION' },
        { key: 'summary.lead.period.from', params: { from: 2030 } },
      ])
    })

    it.each(QUALIFIERS)('given a possible network with qualifier %s, when summarised, then the lead is the text of that qualifier', (qualifier) => {
      expect(summaryOf(constantBerlinArea({ ...POSSIBLE, qualifier })).lead).toEqual([
        { key: `summary.lead.possible.${qualifier}` },
      ])
    })

    it('given a possible network without qualifier, when summarised, then the lead only says that a network is possible', () => {
      expect(summaryOf(constantBerlinArea(POSSIBLE)).lead).toEqual([{ key: 'summary.lead.possible.unspecified' }])
    })

    it.each([DECENTRALISED, NO_DEMAND, NO_INFORMATION, UNKNOWN])('given category $category, when summarised, then the lead is the text of that category', (fields) => {
      expect(summaryOf(constantBerlinArea(fields)).lead).toEqual([{ key: `summary.lead.${fields.category}` }])
    })

    it('given an area without statements (AC6), when summarised, then the lead says that there is no information and nothing else is shown', () => {
      expect(summaryOf({ ...unterDenLindenArea, statements: [], uncoveredYears: [] })).toEqual({
        lead: [{ key: 'summary.lead.NO_INFORMATION' }],
        earlier: [],
        notes: [],
      })
    })
  })

  describe('year of the lead', () => {
    it.each([
      { fields: { ...POSSIBLE, qualifier: 'SUITABILITY_GIVEN' as const }, key: 'summary.lead.possible.SUITABILITY_GIVEN' },
      { fields: DECENTRALISED, key: 'summary.lead.DECENTRALISED' },
      { fields: NO_DEMAND, key: 'summary.lead.NO_RELEVANT_HEAT_DEMAND' },
      { fields: NO_INFORMATION, key: 'summary.lead.NO_INFORMATION' },
      { fields: UNKNOWN, key: 'summary.lead.UNKNOWN' },
    ])('given a change to $fields.category in 2035 (AC2), when summarised, then the lead starts with "from 2035"', ({ fields, key }) => {
      expect(summaryOf(changedIn2035To(fields)).lead).toEqual([
        { key: 'summary.since', params: { year: 2035 } },
        { key },
      ])
    })

    it('given a change to an existing network in 2035 (AC4), when summarised, then the lead does not name 2035 as its start', () => {
      expect(summaryOf(changedIn2035To(EXISTING)).lead).toEqual([{ key: 'summary.lead.existing.BERLIN' }])
    })

    it('given a change to a planned network in 2035 (AC3), when summarised, then the lead does not name 2035 as its start', () => {
      const area = changedIn2035To({ ...PLANNED, expectedPeriod: { from: 2040, until: 2045 } })

      expect(summaryOf(area).lead).toEqual([
        { key: 'summary.lead.planned.unspecified' },
        { key: 'summary.lead.period.between', params: { from: 2040, until: 2045 } },
      ])
    })

    it('given no statement for the last years (AC6), when summarised, then the lead says from when there is no information', () => {
      const area = berlinAreaOf(EXISTING, EXISTING, EXISTING, undefined, undefined)

      expect(summaryOf(area).lead).toEqual([
        { key: 'summary.since', params: { year: 2040 } },
        { key: 'summary.lead.NO_INFORMATION' },
      ])
    })
  })

  describe('earlier states', () => {
    it.each([
      { name: 'a constant Berlin area (AC1)', area: unterDenLindenArea },
      { name: 'a Hamburg area (AC5)', area: rathausmarktArea },
    ])('given $name, when summarised, then there are no earlier states', ({ area }) => {
      expect(summaryOf(area).earlier).toEqual([])
    })

    it('given two changes (AC2), when summarised, then the earlier states are in order of time, without the last one', () => {
      expect(summaryOf(berlinPlannedArea).earlier).toEqual([
        { label: { key: 'summary.asOf', params: { year: 2025 } }, texts: [{ key: 'category.NO_INFORMATION' }] },
        { label: { key: 'summary.since', params: { year: 2030 } }, texts: [{ key: 'qualifier.HIGH_SUITABILITY' }] },
      ])
    })

    it('given an earlier state over several years (AC2), when summarised, then it is named once', () => {
      expect(summaryOf(changedIn2035To(DECENTRALISED)).earlier).toEqual([
        { label: { key: 'summary.asOf', params: { year: 2025 } }, texts: [{ key: 'qualifier.HIGH_SUITABILITY' }] },
      ])
    })

    it('given an earlier planned network with a period, when summarised, then its texts are the category and the period', () => {
      const planned: StatementFields = { ...PLANNED, expectedPeriod: { until: 2030 } }

      expect(summaryOf(berlinAreaOf(planned, EXISTING, EXISTING, EXISTING, EXISTING)).earlier).toEqual([
        {
          label: { key: 'summary.asOf', params: { year: 2025 } },
          texts: [{ key: 'category.HEAT_NETWORK_PLANNED' }, { key: 'period.until', params: { until: 2030 } }],
        },
      ])
    })

    it('given an uncovered year in the middle (AC6), when summarised, then it is an earlier state without information', () => {
      expect(summaryOf(berlinAreaWithUncoveredYear).earlier).toEqual([
        { label: { key: 'summary.asOf', params: { year: 2025 } }, texts: [{ key: 'category.HEAT_NETWORK_EXISTING' }] },
        { label: { key: 'summary.since', params: { year: 2035 } }, texts: [{ key: 'category.NO_INFORMATION' }] },
      ])
    })
  })

  describe('notes', () => {
    it('given a constant existing network in Berlin (AC1, AC4), when summarised, then the notes are the validity and the connection', () => {
      expect(summaryOf(unterDenLindenArea).notes).toEqual([VALIDITY, CONNECTION])
    })

    it.each([POSSIBLE, DECENTRALISED, NO_DEMAND])('given a constant Berlin area with $category (AC1), when summarised, then the only note is the validity', (fields) => {
      expect(summaryOf(constantBerlinArea(fields)).notes).toEqual([VALIDITY])
    })

    it.each([PLANNED, NO_INFORMATION, UNKNOWN])('given a constant Berlin area with $category, when summarised, then there is no note', (fields) => {
      expect(summaryOf(constantBerlinArea(fields)).notes).toEqual([])
    })

    it('given a constant Berlin area without any statement (AC6), when summarised, then there is no note', () => {
      const area = berlinAreaOf(undefined, undefined, undefined, undefined, undefined)

      expect(summaryOf(area).notes).toEqual([])
    })

    it('given a change to decentralised supply (AC2), when summarised, then there is no validity note', () => {
      expect(summaryOf(changedIn2035To(DECENTRALISED)).notes).toEqual([])
    })

    it('given a change to an existing network, when summarised, then the only note is the connection', () => {
      expect(summaryOf(changedIn2035To(EXISTING)).notes).toEqual([CONNECTION])
    })

    it('given an existing network only before a change, when summarised, then there is no connection note', () => {
      const area = berlinAreaOf(EXISTING, DECENTRALISED, DECENTRALISED, DECENTRALISED, DECENTRALISED)

      expect(summaryOf(area).notes).toEqual([])
    })

    it('given an existing network in Hamburg (AC5), when summarised, then the notes are the connection and the target year', () => {
      expect(summaryOf(rathausmarktArea).notes).toEqual([CONNECTION, HAMBURG_TARGET])
    })

    it.each([PLANNED, POSSIBLE, DECENTRALISED, NO_INFORMATION])('given a Hamburg area with $category (AC5), when summarised, then the only note is the target year', (fields) => {
      expect(summaryOf(hamburgAreaOf(fields)).notes).toEqual([HAMBURG_TARGET])
    })
  })

  // Texts of the confirmed plan for #97; German addresses the user formally (ADR-0014).
  describe('catalog texts (AC8)', () => {
    afterEach(async () => {
      await initI18n('en')
    })

    async function expectTexts(parts: readonly TextPart[], en: string, de: string): Promise<void> {
      await initI18n('en')
      expect(translate(parts)).toBe(en)
      await initI18n('de')
      expect(translate(parts)).toBe(de)
    }

    it.each([
      {
        name: 'an existing network in Berlin',
        area: unterDenLindenArea,
        en: 'There is already a heat network in this area (district heating).',
        de: 'In diesem Gebiet gibt es bereits ein Wärmenetz (Fernwärme).',
      },
      {
        name: 'an existing network in Hamburg',
        area: rathausmarktArea,
        en: 'There is already a heat network in this area (district heating, local heating or low-temperature local heating).',
        de: 'In diesem Gebiet gibt es bereits ein Wärmenetz (Fernwärme, Nahwärme oder kalte Nahwärme).',
      },
      {
        name: 'a planned network',
        area: constantBerlinArea(PLANNED),
        en: 'A heat network is planned.',
        de: 'Ein Wärmenetz ist geplant.',
      },
      {
        name: 'a planned extension from 2030 until 2035',
        area: constantBerlinArea({
          ...PLANNED,
          networkKind: 'DISTRICT_HEATING_EXTENSION',
          expectedPeriod: { from: 2030, until: 2035 },
        }),
        en: 'An extension of the district heating network is planned. Connection expected between 2030 and 2035.',
        de: 'Eine Erweiterung des Fernwärmenetzes ist geplant. Anschluss erwartet zwischen 2030 und 2035.',
      },
      {
        name: 'a planned new network from 2030',
        area: constantBerlinArea({ ...PLANNED, networkKind: 'NEW_HEAT_NETWORK', expectedPeriod: { from: 2030 } }),
        en: 'A new heat network is planned. Connection expected from 2030.',
        de: 'Ein neues Wärmenetz ist geplant. Anschluss erwartet ab 2030.',
      },
      {
        name: 'a planned network until 2030',
        area: constantBerlinArea({ ...PLANNED, expectedPeriod: { until: 2030 } }),
        en: 'A heat network is planned. Connection expected by 2030.',
        de: 'Ein Wärmenetz ist geplant. Anschluss erwartet bis 2030.',
      },
      {
        name: 'high suitability',
        area: constantBerlinArea(HIGH_SUITABILITY),
        en: 'A heat network is possible but not planned. The area is well suited and is to be reviewed.',
        de: 'Ein Wärmenetz ist möglich, aber nicht geplant. Das Gebiet ist dafür gut geeignet und soll geprüft werden.',
      },
      {
        name: 'suitability',
        area: constantBerlinArea({ ...POSSIBLE, qualifier: 'SUITABILITY_GIVEN' }),
        en: 'A heat network is possible but not planned. The area is suitable and is to be reviewed.',
        de: 'Ein Wärmenetz ist möglich, aber nicht geplant. Das Gebiet ist dafür geeignet und soll geprüft werden.',
      },
      {
        name: 'own initiative',
        area: constantBerlinArea({ ...POSSIBLE, qualifier: 'OWN_INITIATIVE_REQUIRED' }),
        en: 'A heat network is only possible with own initiative.',
        de: 'Ein Wärmenetz ist nur mit Eigeninitiative möglich.',
      },
      {
        name: 'equal suitability',
        area: constantBerlinArea({ ...POSSIBLE, qualifier: 'EQUALLY_SUITED_FOR_DECENTRALISED' }),
        en: 'A heat network and separate heating per building are equally suitable here.',
        de: 'Ein Wärmenetz und eine eigene Heizung je Gebäude sind hier gleich gut geeignet.',
      },
      {
        name: 'a possible network without qualifier',
        area: constantBerlinArea(POSSIBLE),
        en: 'A heat network is possible but not planned.',
        de: 'Ein Wärmenetz ist möglich, aber nicht geplant.',
      },
      {
        name: 'decentralised supply',
        area: constantBerlinArea(DECENTRALISED),
        en: 'No heat network is intended here. Each building has its own heating.',
        de: 'Hier ist kein Wärmenetz vorgesehen. Jedes Gebäude hat eine eigene Heizung.',
      },
      {
        name: 'no relevant heat demand',
        area: constantBerlinArea(NO_DEMAND),
        en: 'The heat plan states no relevant heat demand for this area.',
        de: 'Für dieses Gebiet nennt der Wärmeplan keinen relevanten Wärmebedarf.',
      },
      {
        name: 'no information',
        area: constantBerlinArea(NO_INFORMATION),
        en: 'The heat plan has no information for this area.',
        de: 'Für dieses Gebiet enthält der Wärmeplan keine Angabe.',
      },
      {
        name: 'an unknown value',
        area: constantBerlinArea(UNKNOWN),
        en: 'MyHeatPlan does not know the value the heat plan gives for this area.',
        de: 'Die Angabe des Wärmeplans für dieses Gebiet ist MyHeatPlan nicht bekannt.',
      },
      {
        name: 'decentralised supply from 2035 on',
        area: changedIn2035To(DECENTRALISED),
        en: 'From 2035: No heat network is intended here. Each building has its own heating.',
        de: 'Ab 2035: Hier ist kein Wärmenetz vorgesehen. Jedes Gebäude hat eine eigene Heizung.',
      },
    ])('given $name, when the lead is translated, then it is complete in English and German', async ({ area, en, de }) => {
      await expectTexts(summaryOf(area).lead, en, de)
    })

    it.each([
      {
        name: 'a constant Berlin area with an existing network',
        area: unterDenLindenArea,
        en: 'According to the heat plan this applies from 2025 to 2045. The heat plan does not say whether the building is connected.',
        de: 'Laut Wärmeplan gilt das von 2025 bis 2045. Ob das Gebäude angeschlossen ist, sagt der Wärmeplan nicht.',
      },
      {
        name: 'a decentralised Hamburg area',
        area: hamburgAreaOf(DECENTRALISED),
        en: 'The Hamburg heat plan only describes the target year 2040. It makes no statement for other years.',
        de: 'Der Hamburger Wärmeplan beschreibt nur das Zieljahr 2040. Für andere Jahre macht er keine Aussage.',
      },
    ])('given $name, when the notes are translated, then they are complete in English and German', async ({ area, en, de }) => {
      await expectTexts(summaryOf(area).notes, en, de)
    })

    it('given two earlier states, when their labels are translated, then they read "As of 2025:" and "From 2030:"', async () => {
      const labels = summaryOf(berlinPlannedArea).earlier.map((state) => state.label)

      await expectTexts(labels, 'As of 2025: From 2030:', 'Stand 2025: Ab 2030:')
    })
  })
})
