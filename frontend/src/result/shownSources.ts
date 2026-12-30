import type { BuildingCheckLookupResponse, FactSource } from '../api/types.ts'
import { canBePermitted } from './geothermalPermission.ts'
import type { ResultTopic } from './resultTopics.ts'

export type SourceTopic = 'heatingToday' | 'heatPump' | 'geothermal' | 'groundYield' | 'solar'

interface ShownSource {
  readonly topic: SourceTopic
  readonly source: FactSource
}

interface Candidate {
  readonly topic: SourceTopic
  readonly isShown: boolean
  readonly source: FactSource | undefined
}

/**
 * The sources of the values that the tab of a topic shows, in the order of its sections. Values of
 * one source topic with the same source and data date share one entry.
 */
export function shownSourcesOf(response: BuildingCheckLookupResponse, topic: ResultTopic): ShownSource[] {
  const candidates = topic === 'heat' ? heatCandidatesOf(response) : photovoltaicsCandidatesOf(response)
  const shown = candidates.flatMap((candidate) =>
    candidate.isShown && candidate.source ? [{ topic: candidate.topic, source: candidate.source }] : [],
  )
  return [...new Map(shown.map((entry) => [sourceKeyOf(entry), entry])).values()]
}

/** Identifies an entry of the shown sources. */
export function sourceKeyOf({ topic, source }: ShownSource): string {
  return `${topic} ${source.sourceId} ${source.dataDate}`
}

function heatCandidatesOf(response: BuildingCheckLookupResponse): Candidate[] {
  return response.city === 'BERLIN' ? berlinCandidatesOf(response) : hamburgCandidatesOf(response)
}

function photovoltaicsCandidatesOf({ solarPotential }: BuildingCheckLookupResponse): Candidate[] {
  return [{ topic: 'solar', isShown: solarPotential?.status === 'AVAILABLE', source: solarPotential?.source }]
}

function berlinCandidatesOf(response: BuildingCheckLookupResponse): Candidate[] {
  const { buildingType, buildingAge, geothermalPermission, groundSourceYield } = response
  const permission = geothermalPermission?.permission
  return [
    { topic: 'heatPump', isShown: buildingType?.category !== undefined, source: buildingType?.source },
    { topic: 'heatPump', isShown: buildingAge?.ageClass !== undefined, source: buildingAge?.source },
    { topic: 'geothermal', isShown: permission !== undefined, source: geothermalPermission?.source },
    {
      topic: 'groundYield',
      isShown: canBePermitted(permission) && groundSourceYield?.yieldClass !== undefined,
      source: groundSourceYield?.source,
    },
  ]
}

function hamburgCandidatesOf(response: BuildingCheckLookupResponse): Candidate[] {
  const { heatingMix, heatPumpAirSource, heatPumpGroundSource } = response
  return [
    { topic: 'heatingToday', isShown: heatingMix?.status === 'AVAILABLE', source: heatingMix?.source },
    ...[heatPumpAirSource, heatPumpGroundSource].map((potential) => ({
      topic: 'heatPump' as const,
      isShown: potential?.buildingSharePercent !== undefined,
      source: potential?.source,
    })),
  ]
}
