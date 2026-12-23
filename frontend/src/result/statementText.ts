import type { SupplyStatement } from '../api/types.ts'
import type { en } from '../i18n/locales/en.ts'

type Category = SupplyStatement['category']
type Qualifier = NonNullable<SupplyStatement['qualifier']>
type NetworkKind = NonNullable<SupplyStatement['networkKind']>
type ExpectedPeriod = NonNullable<SupplyStatement['expectedPeriod']>

type CategoryKey = `category.${keyof typeof en.category}`
type QualifierKey = `qualifier.${keyof typeof en.qualifier}`
type PeriodKey = `period.${keyof typeof en.period}`
type NetworkKindKey = `networkKind.${keyof typeof en.networkKind}`

export type TextKey = CategoryKey | QualifierKey | PeriodKey | NetworkKindKey

/** One translatable part of a statement: a catalog key and its interpolation parameters. */
export interface TextPart {
  readonly key: TextKey
  readonly params?: Readonly<Record<string, number>>
}

// One entry per value of the API contract, so a new value fails the type check.
const CATEGORY_KEYS: Readonly<Record<Category, CategoryKey>> = {
  HEAT_NETWORK_EXISTING: 'category.HEAT_NETWORK_EXISTING',
  HEAT_NETWORK_PLANNED: 'category.HEAT_NETWORK_PLANNED',
  HEAT_NETWORK_POSSIBLE: 'category.HEAT_NETWORK_POSSIBLE',
  DECENTRALISED: 'category.DECENTRALISED',
  NO_RELEVANT_HEAT_DEMAND: 'category.NO_RELEVANT_HEAT_DEMAND',
  NO_INFORMATION: 'category.NO_INFORMATION',
  UNKNOWN: 'category.UNKNOWN',
}

const QUALIFIER_KEYS: Readonly<Record<Qualifier, QualifierKey>> = {
  HIGH_SUITABILITY: 'qualifier.HIGH_SUITABILITY',
  SUITABILITY_GIVEN: 'qualifier.SUITABILITY_GIVEN',
  OWN_INITIATIVE_REQUIRED: 'qualifier.OWN_INITIATIVE_REQUIRED',
  EQUALLY_SUITED_FOR_DECENTRALISED: 'qualifier.EQUALLY_SUITED_FOR_DECENTRALISED',
}

const NETWORK_KIND_KEYS: Readonly<Record<NetworkKind, NetworkKindKey>> = {
  DISTRICT_HEATING_EXTENSION: 'networkKind.DISTRICT_HEATING_EXTENSION',
  NEW_HEAT_NETWORK: 'networkKind.NEW_HEAT_NETWORK',
}

/** The catalog key of a category, e.g. for a headline or a legend. */
export function categoryKey(category: Category): CategoryKey {
  return CATEGORY_KEYS[category]
}

/**
 * Describes an outlook statement (ADR-0004) as translatable parts in reading order: category,
 * qualifier, expected period and network kind. Absent values give no part.
 */
export function describeStatement(statement: SupplyStatement): TextPart[] {
  return [
    { key: categoryKey(statement.category) },
    statement.qualifier && { key: QUALIFIER_KEYS[statement.qualifier] },
    statement.expectedPeriod && periodPart(statement.expectedPeriod),
    statement.networkKind && { key: NETWORK_KIND_KEYS[statement.networkKind] },
  ].filter((part): part is TextPart => part !== undefined)
}

function periodPart({ from, until }: ExpectedPeriod): TextPart | undefined {
  if (from !== undefined && until !== undefined) {
    return { key: 'period.between', params: { from, until } }
  }
  if (from !== undefined) {
    return { key: 'period.from', params: { from } }
  }
  return until === undefined ? undefined : { key: 'period.until', params: { until } }
}
