import { describe, expect, it } from 'vitest'
import type { SupplyStatement } from '../api/types.ts'
import { CATEGORY_STYLES } from './categoryStyles.ts'

type Category = SupplyStatement['category']

const MAIN_CATEGORIES = [
  { category: 'HEAT_NETWORK_EXISTING', color: '#a50f3c' },
  { category: 'HEAT_NETWORK_PLANNED', color: '#ef6c1a' },
  { category: 'HEAT_NETWORK_POSSIBLE', color: '#f4c20d' },
  { category: 'DECENTRALISED', color: '#5b4bb5' },
] as const

// One entry per value of the API contract, so a new value fails the type check.
const ALL_CATEGORIES = Object.keys({
  HEAT_NETWORK_EXISTING: true,
  HEAT_NETWORK_PLANNED: true,
  HEAT_NETWORK_POSSIBLE: true,
  DECENTRALISED: true,
  NO_RELEVANT_HEAT_DEMAND: true,
  NO_INFORMATION: true,
  UNKNOWN: true,
} satisfies Record<Category, true>)

function colorOf(category: Category): string | undefined {
  const style = CATEGORY_STYLES[category]
  return style?.kind === 'solid' ? style.color : undefined
}

describe('CATEGORY_STYLES', () => {
  it('given the categories of the API, when the styles are read, then every category has a style', () => {
    expect(Object.keys(CATEGORY_STYLES).sort()).toEqual([...ALL_CATEGORIES].sort())
  })

  it.each(MAIN_CATEGORIES)(
    'given $category, when its style is read, then it has its checked colour at 75 % opacity',
    ({ category, color }) => {
      expect(CATEGORY_STYLES[category]).toEqual({ kind: 'solid', color, opacity: 0.75 })
    },
  )

  it('given the solid categories, when their colours are compared, then all are distinct', () => {
    const colors = [...MAIN_CATEGORIES.map(({ category }) => category), 'NO_RELEVANT_HEAT_DEMAND' as const].map(colorOf)

    expect(colors).not.toContain(undefined)
    expect(new Set(colors).size).toBe(5)
  })

  it('given no relevant heat demand, when its style is read, then it is a light grey', () => {
    const channels = (colorOf('NO_RELEVANT_HEAT_DEMAND') ?? '').match(/[0-9a-f]{2}/gi)?.map((hex) => parseInt(hex, 16))

    expect(channels).toHaveLength(3)
    expect(Math.max(...channels!) - Math.min(...channels!)).toBeLessThanOrEqual(24)
    expect(Math.min(...channels!)).toBeGreaterThan(127)
  })

  it.each(['NO_INFORMATION', 'UNKNOWN'] as const)('given %s, when its style is read, then it is hatched', (category) => {
    expect(CATEGORY_STYLES[category]).toEqual({ kind: 'hatched' })
  })
})
