import { describe, expect, it } from 'vitest'
import type { BuildingCheckLookupResponse, FactSource } from '../api/types.ts'
import {
  berlinBuildingCheckResponse,
  berlinBuildings,
  berlinGeothermal,
  berlinSolar,
  bothPotentialsResponse,
  buildingAgeOf,
  buildingSource,
  buildingTypeOf,
  geothermalPermissionOf,
  type GeothermalPermissionType,
  geothermalSource,
  groundSourceYieldOf,
  groundYieldSource,
  hamburgHeatingMix,
  hamburgPotentials,
  hamburgSolar,
  heatingMixOf,
  heatPumpSource,
  mixedHeatingResponse,
  noBuildingAge,
  noBuildingType,
  noGeothermalPermission,
  noHeatingMix,
  noPotential,
  noPotentialsResponse,
  noSolarPotential,
  noSuitableHamburgRoof,
  noSuitableRoof,
  potentialOf,
  solarSource,
} from '../test/buildingCheckFixtures.ts'
import { RESULT_TOPICS } from './resultTopics.ts'
import { shownSourcesOf } from './shownSources.ts'

const LARGE_BUILDINGS = buildingTypeOf('LARGE_APARTMENT_BUILDING')
const olderBuildingSource: FactSource = { ...buildingSource, dataDate: '2026-11-02' }
const olderHeatPumpSource: FactSource = { ...heatPumpSource, dataDate: '2026-11-02' }
const otherHeatPumpSource: FactSource = { ...heatPumpSource, sourceId: 'DS-HH-04' }

// The record names every value of the API, so a new value without a test breaks the type check.
const PERMISSIONS: Readonly<Record<GeothermalPermissionType, { yieldShown: boolean }>> = {
  NOT_PERMITTED: { yieldShown: false },
  WATER: { yieldShown: false },
  NO_FURTHER_MEASURES: { yieldShown: true },
  FIRST_BOREHOLE_SUPERVISED: { yieldShown: true },
  ALL_BOREHOLES_SUPERVISED_AND_MONITORED: { yieldShown: true },
}
const PERMISSION_CASES = (Object.keys(PERMISSIONS) as GeothermalPermissionType[]).map((permission) => ({
  permission,
  ...PERMISSIONS[permission],
}))

/** The shown sources of all tabs, one tab after the other, as "topic: source ID, data date". */
function shown(response: BuildingCheckLookupResponse): string[] {
  return RESULT_TOPICS.flatMap((tab) => shownSourcesOf(response, tab)).map(({ topic, source }) => `${topic}: ${source.sourceId}, ${source.dataDate}`)
}

const HEAT_PUMP_BERLIN = 'heatPump: DS-BER-01, 2026-12-25'
const HEAT_PUMP_HAMBURG = 'heatPump: DS-HH-03, 2026-12-24'

describe('shownSourcesOf (#170)', () => {
  it('given all values of a Berlin address, when the sources are listed, then each topic has its source in the order of the sections', () => {
    expect(RESULT_TOPICS.flatMap((tab) => shownSourcesOf(berlinBuildingCheckResponse, tab))).toEqual([
      { topic: 'heatPump', source: buildingSource },
      { topic: 'geothermal', source: geothermalSource },
      { topic: 'groundYield', source: groundYieldSource },
      { topic: 'solar', source: solarSource },
    ])
  })

  it('given all values of a Hamburg address, when the sources are listed, then each topic has its source in the order of the sections', () => {
    const response = hamburgPotentials(
      potentialOf(64),
      potentialOf(100),
      heatingMixOf({ fossilPercent: 100 }),
      noSuitableHamburgRoof,
    )

    expect(shown(response)).toEqual([
      'heatingToday: DS-HH-01, 2026-12-26',
      HEAT_PUMP_HAMBURG,
      'solar: DS-HH-06, 2026-12-26',
    ])
  })

  it.each<{ name: string; response: BuildingCheckLookupResponse; heat: readonly string[]; photovoltaics: readonly string[] }>([
    {
      name: 'all values of a Berlin address',
      response: berlinBuildingCheckResponse,
      heat: ['heatPump', 'geothermal', 'groundYield'],
      photovoltaics: ['solar'],
    },
    {
      name: 'all values of a Hamburg address',
      response: hamburgPotentials(
        potentialOf(64),
        potentialOf(100),
        heatingMixOf({ fossilPercent: 100 }),
        noSuitableHamburgRoof,
      ),
      heat: ['heatingToday', 'heatPump'],
      photovoltaics: ['solar'],
    },
    { name: 'only values about heat', response: mixedHeatingResponse, heat: ['heatingToday', 'heatPump'], photovoltaics: [] },
    {
      name: 'only a value about solar power',
      response: berlinBuildings(noBuildingType, noBuildingAge, noGeothermalPermission, undefined, noSuitableRoof),
      heat: [],
      photovoltaics: ['solar'],
    },
  ])('#196 AC4: given $name, when the sources of a tab are listed, then they are only those of its own values', ({ response, ...tabs }) => {
    for (const tab of RESULT_TOPICS) {
      expect(shownSourcesOf(response, tab).map(({ topic }) => topic), tab).toEqual(tabs[tab])
    }
  })

  it.each(PERMISSION_CASES)('given $permission and a yield, when the sources are listed, then the source of the yield is listed only if the yield is shown: $yieldShown', ({ permission, yieldShown }) => {
    const response = berlinGeothermal(geothermalPermissionOf(permission), groundSourceYieldOf('FROM_30_TO_35'))

    expect(shown(response)).toEqual([
      HEAT_PUMP_BERLIN,
      'geothermal: DS-BER-03, 2026-12-25',
      ...(yieldShown ? ['groundYield: DS-BER-05, 2026-12-25'] : []),
    ])
  })

  it.each<{ name: string; response: BuildingCheckLookupResponse; sources: readonly string[] }>([
    { name: 'only the building type', response: berlinBuildings(LARGE_BUILDINGS, noBuildingAge), sources: [HEAT_PUMP_BERLIN] },
    { name: 'only the building age', response: berlinBuildings(noBuildingType, buildingAgeOf('MIXED')), sources: [HEAT_PUMP_BERLIN] },
    {
      name: 'type and age with different data dates',
      response: berlinBuildings(LARGE_BUILDINGS, buildingAgeOf('MIXED', { source: olderBuildingSource })),
      sources: [HEAT_PUMP_BERLIN, 'heatPump: DS-BER-01, 2026-11-02'],
    },
    {
      name: 'a yield without information about the permission',
      response: berlinGeothermal(noGeothermalPermission, groundSourceYieldOf('FROM_30_TO_35')),
      sources: [HEAT_PUMP_BERLIN],
    },
    {
      name: 'a permission without a yield',
      response: berlinGeothermal(geothermalPermissionOf('NO_FURTHER_MEASURES')),
      sources: [HEAT_PUMP_BERLIN, 'geothermal: DS-BER-03, 2026-12-25'],
    },
    {
      name: 'a Berlin building without a suitable roof',
      response: berlinBuildings(noBuildingType, noBuildingAge, noGeothermalPermission, undefined, noSuitableRoof),
      sources: ['solar: DS-BER-04, 2026-12-25'],
    },
    { name: 'no Berlin value', response: berlinBuildings(noBuildingType, noBuildingAge), sources: [] },
    { name: 'a Berlin answer without the facts', response: { city: 'BERLIN' }, sources: [] },
    { name: 'only one heat pump potential', response: hamburgPotentials(noPotential, potentialOf(100)), sources: [HEAT_PUMP_HAMBURG] },
    { name: 'heat pump potentials of 0 %', response: hamburgPotentials(potentialOf(0), potentialOf(0)), sources: [HEAT_PUMP_HAMBURG] },
    {
      name: 'a heating mix that is completely unknown',
      response: hamburgPotentials(noPotential, noPotential, heatingMixOf({ unknownPercent: 100 })),
      sources: ['heatingToday: DS-HH-01, 2026-12-26'],
    },
    { name: 'no heating mix', response: hamburgHeatingMix(noHeatingMix), sources: [HEAT_PUMP_HAMBURG] },
    { name: 'no Hamburg value', response: noPotentialsResponse, sources: [] },
    { name: 'a Hamburg answer without the facts', response: { city: 'HAMBURG' }, sources: [] },
  ])('given $name, when the sources are listed, then only shown values have a source', ({ response, sources }) => {
    expect(shown(response)).toEqual(sources)
  })

  it.each([
    { difference: 'data dates', source: olderHeatPumpSource },
    { difference: 'source IDs', source: otherHeatPumpSource },
  ])('given two heat pump potentials with different $difference, when the sources are listed, then both are listed', ({ source }) => {
    const response = hamburgPotentials(potentialOf(64), potentialOf(80, { source }))

    const sources = shownSourcesOf(response, 'heat')
    expect(sources).toHaveLength(2)
    expect(sources).toEqual(
      expect.arrayContaining([
        { topic: 'heatPump', source: heatPumpSource },
        { topic: 'heatPump', source },
      ]),
    )
  })

  it.each([
    { city: 'Berlin', response: berlinSolar(noSolarPotential), other: mixedHeatingResponse },
    { city: 'Hamburg', response: hamburgSolar(noSuitableHamburgRoof), other: berlinBuildingCheckResponse },
  ])('given a $city answer that also has facts of the other city, when the sources are listed, then those are left out', ({ response, other }) => {
    expect(shown({ ...other, ...response })).toEqual(shown(response))
  })

  it('given a value without a source, when the sources are listed, then it is left out', () => {
    const response = hamburgPotentials(
      potentialOf(64, { source: undefined }),
      potentialOf(100, { source: undefined }),
    )

    expect(shown(response)).toEqual([])
    expect(shown(bothPotentialsResponse)).toEqual([HEAT_PUMP_HAMBURG])
  })
})
