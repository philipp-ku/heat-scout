import { afterEach, describe, expect, it } from 'vitest'
import type { SupplyStatement } from '../api/types.ts'
import { i18n, initI18n } from '../i18n/i18n.ts'
import { describeStatement, type TextPart } from './statementText.ts'

type Category = SupplyStatement['category']
type Qualifier = NonNullable<SupplyStatement['qualifier']>
type NetworkKind = NonNullable<SupplyStatement['networkKind']>

function statement(fields: Partial<SupplyStatement> & Pick<SupplyStatement, 'category'>): SupplyStatement {
  return { kind: 'BASE_YEAR', referenceYear: 2045, ...fields }
}

// The keys are typed against the catalog; the cast only lets the table pass parameters generically.
function translate(part: TextPart): string {
  return (i18n.t as unknown as (key: string, params?: object) => string)(part.key, part.params)
}

const CATEGORIES: readonly Category[] = [
  'HEAT_NETWORK_EXISTING',
  'HEAT_NETWORK_PLANNED',
  'HEAT_NETWORK_POSSIBLE',
  'DECENTRALISED',
  'NO_RELEVANT_HEAT_DEMAND',
  'NO_INFORMATION',
  'UNKNOWN',
]

const QUALIFIERS: readonly Qualifier[] = [
  'HIGH_SUITABILITY',
  'SUITABILITY_GIVEN',
  'OWN_INITIATIVE_REQUIRED',
  'EQUALLY_SUITED_FOR_DECENTRALISED',
]

const NETWORK_KINDS: readonly NetworkKind[] = ['DISTRICT_HEATING_EXTENSION', 'NEW_HEAT_NETWORK']

describe('describeStatement', () => {
  describe('category', () => {
    it.each(CATEGORIES)('given category %s without further values, when described, then it gives only the category key', (category) => {
      expect(describeStatement(statement({ category }))).toEqual([{ key: `category.${category}` }])
    })
  })

  describe('expected period of a planned network', () => {
    it('given HEAT_NETWORK_PLANNED from 2030 until 2035, when described, then it gives the category and the between key with both years', () => {
      const planned = statement({ category: 'HEAT_NETWORK_PLANNED', expectedPeriod: { from: 2030, until: 2035 } })

      expect(describeStatement(planned)).toEqual([
        { key: 'category.HEAT_NETWORK_PLANNED' },
        { key: 'period.between', params: { from: 2030, until: 2035 } },
      ])
    })

    it('given HEAT_NETWORK_PLANNED from 2030 only (Hamburg "ab 2030"), when described, then it gives the from key', () => {
      const planned = statement({
        kind: 'TARGET',
        referenceYear: 2040,
        category: 'HEAT_NETWORK_PLANNED',
        expectedPeriod: { from: 2030 },
      })

      expect(describeStatement(planned)).toEqual([
        { key: 'category.HEAT_NETWORK_PLANNED' },
        { key: 'period.from', params: { from: 2030 } },
      ])
    })

    it('given HEAT_NETWORK_PLANNED until 2030 only (Berlin "bis 2030"), when described, then it gives the until key', () => {
      const planned = statement({ category: 'HEAT_NETWORK_PLANNED', expectedPeriod: { until: 2030 } })

      expect(describeStatement(planned)).toEqual([
        { key: 'category.HEAT_NETWORK_PLANNED' },
        { key: 'period.until', params: { until: 2030 } },
      ])
    })

    it('given HEAT_NETWORK_PLANNED without a period, when described, then it gives only the category key', () => {
      expect(describeStatement(statement({ category: 'HEAT_NETWORK_PLANNED' }))).toEqual([
        { key: 'category.HEAT_NETWORK_PLANNED' },
      ])
    })
  })

  describe('qualifier', () => {
    it.each(QUALIFIERS)('given HEAT_NETWORK_POSSIBLE with qualifier %s, when described, then it gives the category and the qualifier key', (qualifier) => {
      const possible = statement({ category: 'HEAT_NETWORK_POSSIBLE', qualifier })

      expect(describeStatement(possible)).toEqual([
        { key: 'category.HEAT_NETWORK_POSSIBLE' },
        { key: `qualifier.${qualifier}` },
      ])
    })
  })

  describe('network kind', () => {
    it.each(NETWORK_KINDS)('given HEAT_NETWORK_EXISTING with network kind %s, when described, then it gives the category and the network kind key', (networkKind) => {
      const existing = statement({ category: 'HEAT_NETWORK_EXISTING', networkKind })

      expect(describeStatement(existing)).toEqual([
        { key: 'category.HEAT_NETWORK_EXISTING' },
        { key: `networkKind.${networkKind}` },
      ])
    })

    it('given a planned 2045 statement with period and network kind, when described, then the order is category, period, network kind', () => {
      const planned = statement({
        category: 'HEAT_NETWORK_PLANNED',
        expectedPeriod: { from: 2040, until: 2045 },
        networkKind: 'DISTRICT_HEATING_EXTENSION',
      })

      expect(describeStatement(planned)).toEqual([
        { key: 'category.HEAT_NETWORK_PLANNED' },
        { key: 'period.between', params: { from: 2040, until: 2045 } },
        { key: 'networkKind.DISTRICT_HEATING_EXTENSION' },
      ])
    })
  })

  // The texts only rephrase the source values of ADR-0004 (plan for #74, decision 2); German
  // addresses the user formally (ADR-0014).
  describe('catalog texts', () => {
    afterEach(async () => {
      await initI18n('en')
    })

    it.each([
      { value: statement({ category: 'HEAT_NETWORK_EXISTING' }), en: 'Heat network exists', de: 'Wärmenetz vorhanden' },
      { value: statement({ category: 'HEAT_NETWORK_PLANNED' }), en: 'Heat network planned', de: 'Wärmenetz geplant' },
      { value: statement({ category: 'HEAT_NETWORK_POSSIBLE' }), en: 'Heat network possible', de: 'Wärmenetz möglich' },
      {
        value: statement({ category: 'DECENTRALISED' }),
        en: 'Decentralised supply (each building has its own heating)',
        de: 'Dezentrale Versorgung (jedes Gebäude heizt selbst)',
      },
      {
        value: statement({ category: 'NO_RELEVANT_HEAT_DEMAND' }),
        en: 'No relevant heat demand',
        de: 'Kein relevanter Wärmebedarf',
      },
      { value: statement({ category: 'NO_INFORMATION' }), en: 'No information', de: 'Keine Angabe' },
      {
        value: statement({ category: 'UNKNOWN' }),
        en: 'Unknown value in the source data',
        de: 'Unbekannte Angabe in den Quelldaten',
      },
    ])('given category $value.category, when translated, then English is "$en" and German is "$de"', async ({ value, en, de }) => {
      const [categoryPart] = describeStatement(value)

      await initI18n('en')
      expect(translate(categoryPart)).toBe(en)
      await initI18n('de')
      expect(translate(categoryPart)).toBe(de)
    })

    it.each([
      {
        qualifier: 'HIGH_SUITABILITY',
        en: 'Review area with high suitability for a heat network',
        de: 'Prüfgebiet mit hoher Eignung für ein Wärmenetz',
      },
      {
        qualifier: 'SUITABILITY_GIVEN',
        en: 'Review area, suitable for a heat network',
        de: 'Prüfgebiet, Eignung für ein Wärmenetz gegeben',
      },
      {
        qualifier: 'OWN_INITIATIVE_REQUIRED',
        en: 'Heat network expansion only with own initiative',
        de: 'Wärmenetzausbau nur mit Eigeninitiative',
      },
      {
        qualifier: 'EQUALLY_SUITED_FOR_DECENTRALISED',
        en: 'Equally suited for a heat network and decentralised supply',
        de: 'Für Wärmenetz und dezentrale Versorgung gleich gut geeignet',
      },
    ] as const)('given qualifier $qualifier, when translated, then English is "$en" and German is "$de"', async ({ qualifier, en, de }) => {
      const [, qualifierPart] = describeStatement(statement({ category: 'HEAT_NETWORK_POSSIBLE', qualifier }))

      await initI18n('en')
      expect(translate(qualifierPart)).toBe(en)
      await initI18n('de')
      expect(translate(qualifierPart)).toBe(de)
    })

    it.each([
      {
        period: { from: 2030, until: 2035 },
        en: 'Connection expected between 2030 and 2035',
        de: 'Anschluss erwartet zwischen 2030 und 2035',
      },
      { period: { from: 2030 }, en: 'Connection expected from 2030', de: 'Anschluss erwartet ab 2030' },
      { period: { until: 2030 }, en: 'Connection expected by 2030', de: 'Anschluss erwartet bis 2030' },
    ])('given the period $period, when translated, then English is "$en" and German is "$de"', async ({ period, en, de }) => {
      const [, periodPart] = describeStatement(statement({ category: 'HEAT_NETWORK_PLANNED', expectedPeriod: period }))

      await initI18n('en')
      expect(translate(periodPart)).toBe(en)
      await initI18n('de')
      expect(translate(periodPart)).toBe(de)
    })

    it.each([
      {
        networkKind: 'DISTRICT_HEATING_EXTENSION',
        en: 'Extension of the district heating network',
        de: 'Erweiterung des Fernwärmenetzes',
      },
      { networkKind: 'NEW_HEAT_NETWORK', en: 'Construction of a new heat network', de: 'Neubau eines Wärmenetzes' },
    ] as const)('given network kind $networkKind, when translated, then English is "$en" and German is "$de"', async ({ networkKind, en, de }) => {
      const [, networkKindPart] = describeStatement(statement({ category: 'HEAT_NETWORK_EXISTING', networkKind }))

      await initI18n('en')
      expect(translate(networkKindPart)).toBe(en)
      await initI18n('de')
      expect(translate(networkKindPart)).toBe(de)
    })
  })
})
