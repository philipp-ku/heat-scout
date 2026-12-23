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
  },
} as const
