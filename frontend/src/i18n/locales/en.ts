// Source catalog of the user interface texts (ADR-0014). It is the only place that defines keys.
export const en = {
  disclaimer: 'MyHeatPlan is for orientation only and does not replace professional advice.',
  // The start view (US-704). Question and answer are the claim of docs/brand.md.
  introduction: {
    question: 'District heating or heat pump?',
    answer: 'The heat plan at a glance.',
    text: 'For addresses in Berlin and Hamburg, MyHeatPlan shows whether and from when a heat network is planned and what is known about heat pumps.',
  },
  // The page with all data sources (US-502). Its title is also the text of the link to it.
  sourcesPage: {
    title: 'Data sources',
    back: 'Back to the map',
    introduction: 'MyHeatPlan shows data of the cities of Berlin and Hamburg. We have modified the data for display.',
    credit: 'Credit:',
    license: 'License:',
    group: {
      BERLIN: 'Berlin',
      HAMBURG: 'Hamburg',
      MAP: 'Map',
    },
    content: {
      heatPlanAndBuildings: 'Heat plan, building type and building age',
      heatPlan: 'Heat plan',
      addresses: 'Addresses',
      geothermalPermission: 'Permission for geothermal energy',
      solar: 'Solar power from the roof',
      groundYield: 'Heat from the ground',
      heatingMix: 'Types of heating',
      heatPumpPotential: 'Heat pump potential',
      baseMap: 'Background map',
    },
    baseMapOwner: 'OpenStreetMap contributors, prepared by Protomaps',
  },
  search: {
    label: 'Address',
    notFound: 'Address not found. MyHeatPlan covers only Berlin and Hamburg so far.',
    outsideCoverage: 'This address is outside Berlin and Hamburg. MyHeatPlan covers only these two cities so far.',
    invalidInput: 'Please enter a street and house number.',
    unavailable: 'The search is currently unavailable. Please try again later.',
  },
  map: {
    attribution: {
      dataset: 'Dataset',
      modified: 'data modified',
    },
    title: 'Map view',
    heatPlan: 'Heat plan',
    city: {
      BERLIN: 'Berlin',
      HAMBURG: 'Hamburg',
    },
    year: 'Year',
    legend: 'Legend',
    marker: 'Selected address',
    zoomHint: 'Zoom in to see the heat supply areas.',
    failed: 'The heat supply areas could not be loaded.',
    noAddressNearby: 'There is no address near this place. MyHeatPlan covers only Berlin and Hamburg so far.',
    addressFailed: 'The address could not be determined. Please try again later.',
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
    boundaryHint: 'This address is on an area boundary. The adjacent areas are therefore shown as well.',
    nearestHint: 'This address is not in any area of the heat plan. The nearest area is shown.',
    relation: {
      CONTAINS: 'Area of this address',
      NEAREST: 'Nearest area',
      NEARBY: 'Adjacent area',
    },
  },
  // Existing heating in the area of a Hamburg address (US-304). "Electric" also contains night storage heaters, so no
  // text may present it as the share of heat pumps.
  heatingMix: {
    title: 'How buildings in this area are heated',
    introduction: 'Share of the buildings by type of heating:',
    type: {
      heatNetwork: 'Heat network',
      fossil: 'Natural gas, oil or coal',
      electric: 'Electricity, for example heat pump or night storage heater',
      biogenic: 'Wood, pellets or biomethane',
      unknown: 'Heating not known',
    },
    share: '{{percent}}\u00a0%',
    note:
      'The values describe the existing heating in the whole area, not the single building and not the heat plan. They come mostly from the 2022 census. Things may have changed since then.',
    allUnknown: 'For this area, the data do not say how the buildings are heated.',
    noInformation: 'No information is available.',
    nearestHint: 'This address is not in any area of these data. The values of the nearest area are shown.',
    failed: 'The information on current heating is currently unavailable. Please try again later.',
  },
  // Potential of heat pumps in the area of a Hamburg address (US-301).
  heatPump: {
    title: 'Heat pumps in this area',
    type: {
      GROUND_SOURCE: 'Ground-source heat pump',
      AIR_SOURCE: 'Air-source heat pump',
    },
    value: '<strong>{{percent}}\u00a0% of the buildings</strong> in this area could theoretically be heated with it.',
    // Only for 100 % of the air-source heat pumps: 83 % of the areas had it on 2026-12-24.
    usualInHamburg: 'This is the case in most areas of Hamburg.',
    noInformation: 'No information is available.',
    nearestHint: 'This address is not in any area of these data. The values of the nearest area are shown.',
    note:
      'The values are a theoretical estimate for the whole area, not for the single building. A heat pump may be possible even if the value is low. A specialist can assess whether it suits the building.',
    failed: 'The information on heat pumps is currently unavailable. Please try again later.',
  },
  // Buildings in the block of a Berlin address (US-302). Type and age only rephrase the source values.
  building: {
    title: 'Buildings in this block',
    typeTitle: 'Building type',
    type: {
      DETACHED_HOUSE: 'Mostly single-family houses',
      TERRACED_HOUSE: 'Mostly terraced houses',
      APARTMENT_BUILDING: 'Mostly apartment buildings',
      LARGE_APARTMENT_BUILDING: 'Mostly large apartment buildings',
      NON_RESIDENTIAL_BUILDING: 'Mostly non-residential buildings',
      UNKNOWN: 'The data state the building type as unknown.',
    },
    // The age covers only residential buildings, the type all heated buildings.
    ageTitle: 'Construction period of the residential buildings',
    age: {
      BEFORE_1919: 'Mostly before 1919',
      FROM_1919_TO_1948: 'Mostly 1919 to 1948',
      FROM_1949_TO_1978: 'Mostly 1949 to 1978',
      FROM_1979_TO_1990: 'Mostly 1979 to 1990',
      FROM_1991_TO_2000: 'Mostly 1991 to 2000',
      FROM_2001_TO_2010: 'Mostly 2001 to 2010',
      FROM_2011_TO_2019: 'Mostly 2011 to 2019',
      SINCE_2020: 'Mostly 2020 or later',
      MIXED: 'Various construction years, no period predominates',
      NO_RESIDENTIAL_BUILDINGS: 'The data list no residential buildings here.',
    },
    noInformation: 'No information is available.',
    nearestHint: 'This address is not in any block of these data. The value is that of the nearest block.',
    note:
      'The information describes the whole block. Single buildings may be of a different type or age.',
    failed: 'The information on the buildings is currently unavailable. Please try again later.',
  },
  // Heat pump hint at a Berlin address (US-303). Levels and reasons follow the rules of R-013.
  heatPumpHint: {
    title: 'Assessment for a heat pump',
    level: {
      GOOD_CONDITIONS: 'Good conditions',
      POSSIBLE: 'Possible, needs a closer look',
      MORE_COMPLEX: 'Possible, but usually more complex',
    },
    noLevel: 'No assessment possible',
    reason: {
      HOUSES_FROM_1979:
        'Mostly single-family or terraced houses, built from 1979 on: a heat pump is usually a realistic option here.',
      HOUSES_OLDER_OR_MIXED_AGE:
        'Mostly single-family or terraced houses, built before 1979 or in various years: a heat pump is usually a realistic option here. Have the radiators and the flow temperature checked first.',
      APARTMENTS_FROM_1979:
        'Mostly apartment buildings, built from 1979 on: a heat pump is possible, but the building needs a closer look.',
      APARTMENTS_OLDER_OR_MIXED_AGE:
        'Mostly apartment buildings, built before 1979 or in various years: a heat pump is possible, but usually needs more planning. Have the individual case checked.',
      NON_RESIDENTIAL_BUILDINGS:
        'Most buildings here are non-residential. These data do not support an assessment for them.',
      BUILDING_TYPE_UNKNOWN: 'The building type is not known. No assessment is possible without it.',
      BUILDING_AGE_UNKNOWN:
        'The construction period of the residential buildings is not known. No assessment is possible without it.',
    },
    notUnsuitable: 'This does not mean that a heat pump is unsuitable.',
    heatNetwork: {
      existing: 'A connection to the existing heat network may also be an alternative.',
      planned: 'A connection to the planned heat network may also be an alternative.',
    },
    orientation:
      'This assessment is for orientation and is not advice. MyHeatPlan derives it from building type and construction period with its own rules.',
  },
  // Geothermal use at a Berlin address (US-305). No text may say that a permit exists.
  geothermal: {
    title: 'Geothermal energy at this address',
    permission: {
      NOT_PERMITTED:
        "<strong>According to the city's data, geothermal use is not permitted here.</strong> The address is in a water protection area, so a ground-source heat pump is not an option. Air-source heat pumps are not affected by this.",
      NO_FURTHER_MEASURES:
        '<strong>Geothermal use can be permitted here in principle.</strong> The data name no special requirements for this place.',
      FIRST_BOREHOLE_SUPERVISED:
        '<strong>Geothermal use can be permitted here in principle.</strong> At least the first borehole must be supervised by a geologist.',
      ALL_BOREHOLES_SUPERVISED_AND_MONITORED:
        '<strong>Geothermal use can be permitted here in principle.</strong> All boreholes must be supervised by a geologist. Their sealing must be monitored automatically and documented.',
      WATER: 'The data list this place as water. No information about geothermal use is available.',
    },
    noInformation: 'No information is available.',
    nearestHint: 'This address is not in any area of these data. The nearest area is shown.',
    note: 'This information is for orientation and is not a permit. The water authority decides every case.',
    permitLink: 'Information from the city about the permit',
    failed: 'The information on geothermal use is currently unavailable. Please try again later.',
  },
  // Heat from the ground at a Berlin address (US-307), shown only where geothermal use can be permitted. The lower
  // bounds are exclusive.
  groundYield: {
    title: 'Heat from the ground',
    value: {
      UP_TO_25: 'Up to 25 watts per metre of borehole',
      FROM_25_TO_30: 'Over 25 to 30 watts per metre of borehole',
      FROM_30_TO_35: 'Over 30 to 35 watts per metre of borehole',
      FROM_35_TO_40: 'Over 35 to 40 watts per metre of borehole',
      FROM_40_TO_45: 'Over 40 to 45 watts per metre of borehole',
      ABOVE_45: 'Over 45 watts per metre of borehole',
    },
    // Shares of the classes: R-040.
    meaning:
      'The higher the value, the fewer metres of borehole are needed for the same heat. For most addresses in Berlin it is between 30 and 40.',
    basis:
      'Calculated by the city for a detached house with two boreholes of 100 metres each, for heating and hot water. The value does not apply to larger buildings. The borehole data are from 2018.',
    orientation:
      'The value is for orientation and does not replace planning by a specialist company. The permitted drilling depth may be lower.',
    noInformation: 'No information is available.',
  },
  // Solar potential of the building at the address (US-306), calculated by the city. The unit kWp is documented for
  // Hamburg (R-041) and inferred for Berlin (R-039).
  solar: {
    title: 'Solar power from the roof',
    power: '<strong>Up to {{power}}\u00a0kWp possible</strong>',
    area: 'Suitable roof area according to the city: about {{area}}\u00a0m².',
    powerUnit: 'kWp (kilowatt peak) is the maximum output of the system in full sun.',
    noteLink: 'Note',
    // One text for every note code of the API.
    note: {
      AREA_CONTRADICTS_POWER:
        'The city states a roof area for this building that does not match the possible power. We therefore do not show the area. The power in kWp is as stated in the data of the city.',
    },
    building:
      'The value is for the whole building, even if it has several house numbers. Garages and outbuildings are not included.',
    noSuitableRoof: 'The data show no suitable roof area for this building.',
    noInformation:
      'No information is available for this address, for example because no building can be assigned to it with certainty.',
    monument:
      'The data mark the building as a monument. Check a solar installation with the monument authority first.',
    estimate: 'This is a calculated estimate. It does not replace advice or an inspection of the roof.',
    calculatorLink: {
      BERLIN: 'Continue in the solar calculator of the city of Berlin',
      HAMBURG: 'Continue in the solar calculator of the city of Hamburg',
    },
    failed: 'The information on the solar potential is currently unavailable. Please try again later.',
  },
  // Source of a shown value; its other parts are the texts of map.attribution.
  source: {
    label: 'Source:',
    date: {
      IMPORT_DATE: 'Data retrieved on {{date}}.',
      REVISION_DATE: 'Data as of {{date}}.',
    },
  },
  // Summary of an area at the address: full sentences for the latest state, year labels and notes.
  summary: {
    asOf: 'As of {{year}}:',
    since: 'From {{year}}:',
    lead: {
      existing: {
        BERLIN: 'There is already a heat network in this area (district heating).',
        HAMBURG:
          'There is already a heat network in this area (district heating, local heating or low-temperature local heating).',
      },
      planned: {
        DISTRICT_HEATING_EXTENSION: 'An extension of the district heating network is planned.',
        NEW_HEAT_NETWORK: 'A new heat network is planned.',
        unspecified: 'A heat network is planned.',
      },
      period: {
        between: 'Connection expected between {{from}} and {{until}}.',
        from: 'Connection expected from {{from}}.',
        until: 'Connection expected by {{until}}.',
      },
      possible: {
        HIGH_SUITABILITY: 'A heat network is possible but not planned. The area is well suited and is to be reviewed.',
        SUITABILITY_GIVEN: 'A heat network is possible but not planned. The area is suitable and is to be reviewed.',
        OWN_INITIATIVE_REQUIRED: 'A heat network is only possible with own initiative.',
        EQUALLY_SUITED_FOR_DECENTRALISED: 'A heat network and separate heating per building are equally suitable here.',
        unspecified: 'A heat network is possible but not planned.',
      },
      DECENTRALISED: 'No heat network is intended here. Each building has its own heating.',
      NO_RELEVANT_HEAT_DEMAND: 'The heat plan states no relevant heat demand for this area.',
      NO_INFORMATION: 'The heat plan has no information for this area.',
      UNKNOWN: 'MyHeatPlan does not know the value the heat plan gives for this area.',
    },
    note: {
      validity: 'According to the heat plan this applies from {{from}} to {{until}}.',
      connection: 'The heat plan does not say whether the building is connected.',
      hamburgTarget:
        'The Hamburg heat plan only describes the target year {{year}}. It makes no statement for other years.',
    },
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
} as const
