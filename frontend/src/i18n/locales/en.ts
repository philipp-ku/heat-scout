// Source catalog of the user interface texts (ADR-0014). It is the only place that defines keys.
export const en = {
  search: {
    label: 'Address',
    notFound: 'Address not found. HeatScout covers only Berlin and Hamburg so far.',
    outsideCoverage: 'This address is outside Berlin and Hamburg. HeatScout covers only these two cities so far.',
    invalidInput: 'Please enter a street and house number.',
    unavailable: 'The search is currently unavailable. Please try again later.',
  },
  map: {
    attribution: {
      dataset: 'Dataset',
      modified: 'data modified',
    },
    title: 'Map view',
    year: 'Year',
    hamburgNote:
      'The Hamburg heat plan only has a statement for {{year}}. In other years Hamburg is hatched.',
    legend: 'Legend',
    marker: 'Selected address',
    zoomHint: 'Zoom in to see the heat supply areas.',
    failed: 'The heat supply areas could not be loaded.',
    period: {
      between: '{{from}}–{{until}}',
      from: 'from {{from}}',
      until: 'until {{until}}',
    },
  },
  result: {
    title: 'Heat supply at this address',
    loading: 'Loading…',
    failed: 'The result is currently unavailable. Please try again later.',
    noInformation: 'The heat plan has no information for this location.',
    boundaryHint: 'Your address is on an area boundary. The adjacent areas are therefore shown as well.',
    nearestHint: 'Your address is not in any area of the heat plan. The nearest area is shown.',
    relation: {
      CONTAINS: 'Area of your address',
      NEAREST: 'Nearest area',
      NEARBY: 'Adjacent area',
    },
    headline: 'Target {{year}}: {{category}}',
    targetYear: '{{year}} (target)',
    uncoveredNote: 'The heat plan makes no statement for {{years}}.',
  },
  // Plain-language texts of the outlook statements (ADR-0004); they only rephrase the source values.
  category: {
    HEAT_NETWORK_EXISTING: 'Heat network exists',
    HEAT_NETWORK_PLANNED: 'Heat network planned',
    HEAT_NETWORK_POSSIBLE: 'Heat network possible',
    DECENTRALISED: 'Decentralised supply (each building has its own heating)',
    NO_RELEVANT_HEAT_DEMAND: 'No relevant heat demand',
    NO_INFORMATION: 'No information',
    UNKNOWN: 'Unknown value in the source data',
  },
  qualifier: {
    HIGH_SUITABILITY: 'Review area with high suitability for a heat network',
    SUITABILITY_GIVEN: 'Review area, suitable for a heat network',
    OWN_INITIATIVE_REQUIRED: 'Heat network expansion only with own initiative',
    EQUALLY_SUITED_FOR_DECENTRALISED: 'Equally suited for a heat network and decentralised supply',
  },
  period: {
    between: 'Connection expected between {{from}} and {{until}}',
    from: 'Connection expected from {{from}}',
    until: 'Connection expected by {{until}}',
  },
  networkKind: {
    DISTRICT_HEATING_EXTENSION: 'Extension of the district heating network',
    NEW_HEAT_NETWORK: 'Construction of a new heat network',
  },
} as const
