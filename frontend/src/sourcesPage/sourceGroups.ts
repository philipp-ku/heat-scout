import type { en } from '../i18n/locales/en.ts'
import { DATA_SOURCES, type DataSource, type SourceId } from '../sources.ts'

/** What the app uses a source for. */
type Content = keyof typeof en.sourcesPage.content

export interface ListedSource extends DataSource {
  readonly sourceId: string
  readonly content: Content
}

export interface SourceGroup {
  readonly id: keyof typeof en.sourcesPage.group
  readonly sources: readonly ListedSource[]
}

/** All used data sources in the order of the page. */
export const SOURCE_GROUPS: readonly SourceGroup[] = [
  {
    id: 'BERLIN',
    sources: [
      listed('DS-BER-01', 'heatPlanAndBuildings'),
      listed('DS-BER-02', 'addresses'),
      listed('DS-BER-03', 'geothermalPermission'),
      listed('DS-BER-04', 'solar'),
      listed('DS-BER-05', 'groundYield'),
    ],
  },
  {
    id: 'HAMBURG',
    sources: [
      listed('DS-HH-04', 'heatPlan'),
      listed('DS-HH-05', 'addresses'),
      listed('DS-HH-01', 'heatingMix'),
      listed('DS-HH-03', 'heatPumpPotential'),
      listed('DS-HH-06', 'solar'),
    ],
  },
  { id: 'MAP', sources: [listed('DS-MAP-01', 'baseMap')] },
]

function listed(sourceId: SourceId, content: Content): ListedSource {
  return { ...DATA_SOURCES[sourceId], sourceId, content }
}
