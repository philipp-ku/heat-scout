import { describe, expect, it } from 'vitest'
import { type BaseYear, type City, DEFAULT_CITY, HEAT_PLANS, yearInPlan } from './heatPlans.ts'

const CITIES = Object.keys(HEAT_PLANS) as City[]

describe('HEAT_PLANS', () => {
  it('given both heat plans, when their years are read, then Berlin has five and Hamburg only 2040', () => {
    expect(HEAT_PLANS.BERLIN.years).toEqual([2025, 2030, 2035, 2040, 2045])
    expect(HEAT_PLANS.HAMBURG.years).toEqual([2040])
  })

  it.each(CITIES)('given the plan of %s, when its default year is read, then it is 2040 and belongs to the plan', (city) => {
    const { years, defaultYear } = HEAT_PLANS[city]

    expect(defaultYear).toBe(2040)
    expect(years).toContain(defaultYear)
  })

  it('given the plan of Berlin, when its bounds are read, then they are the bounding box of the data', () => {
    expect(HEAT_PLANS.BERLIN.bounds).toEqual([
      [13.077, 52.33],
      [13.764, 52.679],
    ])
  })

  it('given the plan of Hamburg, when its bounds are read, then they frame the city without the island of Neuwerk', () => {
    const [[west, south], [east, north]] = HEAT_PLANS.HAMBURG.bounds
    const neuwerkLongitude = 8.5

    expect(west).toBeGreaterThan(neuwerkLongitude)
    expect(west).toBeCloseTo(9.73, 1)
    expect(south).toBeCloseTo(53.39, 1)
    expect(east).toBeCloseTo(10.33, 1)
    expect(north).toBeCloseTo(53.74, 1)
  })

  it('given no choice yet, when the default plan is read, then it is Berlin', () => {
    expect(DEFAULT_CITY).toBe('BERLIN')
  })
})

describe('yearInPlan', () => {
  it.each<{ city: City; year: BaseYear; expected: BaseYear }>([
    { city: 'HAMBURG', year: 2025, expected: 2040 },
    { city: 'HAMBURG', year: 2045, expected: 2040 },
    { city: 'HAMBURG', year: 2040, expected: 2040 },
    { city: 'BERLIN', year: 2040, expected: 2040 },
    { city: 'BERLIN', year: 2030, expected: 2030 },
  ])('given $year, when the plan of $city is selected, then the year is $expected', ({ city, year, expected }) => {
    expect(yearInPlan(city, year)).toBe(expected)
  })
})
