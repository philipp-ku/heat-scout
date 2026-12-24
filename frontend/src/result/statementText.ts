import type { SupplyStatement } from '../api/types.ts'
import type { en } from '../i18n/locales/en.ts'

export type Category = SupplyStatement['category']
export type Qualifier = NonNullable<SupplyStatement['qualifier']>
export type NetworkKind = NonNullable<SupplyStatement['networkKind']>
type ExpectedPeriod = NonNullable<SupplyStatement['expectedPeriod']>

type CategoryKey = `category.${keyof typeof en.category}`
type QualifierKey = `qualifier.${keyof typeof en.qualifier}`
type PeriodKey = `period.${keyof typeof en.period}`
export type SummaryKey = `summary.${LeafPath<typeof en.summary>}`

/** The dotted paths to all texts of a part of the catalog. */
type LeafPath<T> = {
  [K in keyof T & string]: T[K] extends string ? K : `${K}.${LeafPath<T[K]>}`
}[keyof T & string]

export type TextKey = CategoryKey | QualifierKey | PeriodKey | SummaryKey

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

/** The catalog key of a category, e.g. for a legend. */
export function categoryKey(category: Category): CategoryKey {
  return CATEGORY_KEYS[category]
}

/**
 * Describes an outlook statement (ADR-0004) as translatable parts in reading order: category,
 * qualifier and expected period. Absent values give no part.
 */
export function describeStatement(statement: SupplyStatement): TextPart[] {
  return [
    { key: categoryKey(statement.category) },
    statement.qualifier && { key: QUALIFIER_KEYS[statement.qualifier] },
    statement.expectedPeriod && periodPart('period', statement.expectedPeriod),
  ].filter((part): part is TextPart => part !== undefined)
}

/** The text of an expected period from the given group of the catalog; an empty period gives none. */
export function periodPart(
  group: 'period' | 'summary.lead.period',
  { from, until }: ExpectedPeriod,
): TextPart | undefined {
  if (from !== undefined && until !== undefined) {
    return { key: `${group}.between`, params: { from, until } }
  }
  if (from !== undefined) {
    return { key: `${group}.from`, params: { from } }
  }
  return until === undefined ? undefined : { key: `${group}.until`, params: { until } }
}
