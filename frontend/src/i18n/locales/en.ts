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
    introduction: 'MyHeatPlan shows data of the cities of Berlin and Hamburg. The data have been modified for display.',
    credit: 'Credit:',
    license: 'License:',
    group: {
      BERLIN: 'Berlin',
      HAMBURG: 'Hamburg',
      MAP: 'Map',
    },
    content: {
      heatPlanAndBuildings: 'Heat plan, building type and construction period',
      heatPlan: 'Heat plan',
      addresses: 'Addresses',
      geothermalPermission: 'Permit for geothermal energy',
      solar: 'Solar power from the roof',
      groundYield: 'Heat from the ground',
      heatingMix: 'Heating today',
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
    unavailable: 'The search is not working at the moment. Please try again later.',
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
    zoomHint: 'Please zoom in to see the areas of the heat plan.',
    failed: 'The areas of the heat plan could not be loaded. Please move the map or try again later.',
    noAddressNearby: 'There is no address near this place. MyHeatPlan covers only Berlin and Hamburg so far.',
    addressFailed: 'The address could not be determined. Please try again later.',
    period: {
      between: '{{from}}–{{until}}',
      from: 'from {{from}}',
      until: 'until {{until}}',
    },
  },
  result: {
    heading: 'Result for {{address}}',
    tabs: { label: 'Topics', heat: 'Heat', photovoltaics: 'Photovoltaics' },
    title: 'Heat supply',
    loading: 'Loading…',
    failed: 'The information on the heat supply could not be loaded. Please try again later.',
    noInformation: 'The heat plan has no information for this place. The map shows the areas nearby.',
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
    title: 'Heating today',
    // The visible line next to the answer. It must keep the whole area and the year.
    limits: 'Share of the buildings in the whole area, mostly as of 2022',
    // Visible if this share is larger than the one in the answer.
    unknownShare: 'For {{percent}}\u00a0% of the buildings, the heating is not known.',
    type: {
      heatNetwork: 'Heat network',
      fossil: 'Natural gas, oil or coal',
      electric: 'Electricity, for example heat pump or night storage heater',
      biogenic: 'Wood, pellets or biomethane',
      unknown: 'Heating not known',
    },
    share: '{{percent}}\u00a0%',
    note:
      'The values describe the existing heating, not the heat plan and not the single building. They come mostly from the 2022 census. Things may have changed since then.',
    allUnknown: 'For this area, the data do not say how the buildings are heated.',
    noInformation: 'The data have no information on this.',
    nearestHint: 'The data have no information for this address itself. The values are for the nearest area.',
    failed: 'The information on heating today could not be loaded. Please try again later.',
  },
  // Title and error of the heat pump section in both cities; the other texts are the potential in the area of a Hamburg
  // address (US-301).
  heatPump: {
    title: 'Heat pump',
    airSource: 'Air-source: {{percent}}\u00a0% of the buildings',
    groundSource: 'Ground-source: {{percent}}\u00a0% of the buildings',
    noAirSource: 'Air-source: no information',
    noGroundSource: 'Ground-source: no information',
    // The visible line next to the shares. It must keep "in the area" and "theoretically".
    limits: 'This share of the buildings in the area could theoretically be heated with it.',
    // Only for 100 % of the air-source heat pumps: 83 % of the areas had it on 2026-12-24.
    usualInHamburg: 'For air-source heat pumps, 100\u00a0% applies in most areas of Hamburg.',
    note:
      'The value is not about the single building. A heat pump may be possible even if the value is low. A specialist company can assess whether it suits the building.',
    noInformation:
      'The data have no information on this. A specialist company can assess whether a heat pump suits the building.',
    nearestHint: 'The data have no information for this address itself. The values are for the nearest area.',
    failed: 'The information on heat pumps could not be loaded. Please try again later.',
  },
  // Buildings in the block of a Berlin address (US-302). Type and age only rephrase the source values.
  building: {
    // The visible line below the assessment. It must say that the values are those of the block.
    block: 'In this block: {{type}}, {{age}}',
    type: {
      DETACHED_HOUSE: 'mostly single-family houses',
      TERRACED_HOUSE: 'mostly terraced houses',
      APARTMENT_BUILDING: 'mostly apartment buildings',
      LARGE_APARTMENT_BUILDING: 'mostly large apartment buildings',
      NON_RESIDENTIAL_BUILDING: 'mostly non-residential buildings',
      UNKNOWN: 'building type unknown according to the data',
    },
    noType: 'no information on the building type',
    // The age covers only residential buildings, the type all heated buildings.
    age: {
      BEFORE_1919: 'residential buildings mostly before 1919',
      FROM_1919_TO_1948: 'residential buildings mostly 1919 to 1948',
      FROM_1949_TO_1978: 'residential buildings mostly 1949 to 1978',
      FROM_1979_TO_1990: 'residential buildings mostly 1979 to 1990',
      FROM_1991_TO_2000: 'residential buildings mostly 1991 to 2000',
      FROM_2001_TO_2010: 'residential buildings mostly 2001 to 2010',
      FROM_2011_TO_2019: 'residential buildings mostly 2011 to 2019',
      SINCE_2020: 'residential buildings mostly 2020 or later',
      MIXED: 'residential buildings of various years, no period predominates',
      NO_RESIDENTIAL_BUILDINGS: 'no residential buildings listed in the data',
    },
    noAge: 'no information on the construction period',
    // "all" also stands for a single shown value.
    nearestHint: {
      all: 'The data have no information for this address itself. The information is for the nearest block.',
      type: 'The building type is that of the nearest block.',
      age: 'The construction period is that of the nearest block.',
    },
  },
  // Heat pump hint at a Berlin address (US-303). Levels and reasons follow the rules of R-013.
  heatPumpHint: {
    level: {
      GOOD_CONDITIONS: 'Good conditions',
      POSSIBLE: 'Possible, needs a closer look',
      MORE_COMPLEX: 'Possible, but usually more complex',
    },
    noLevel: 'No assessment possible',
    reason: {
      HOUSES_FROM_1979:
        'For single-family and terraced houses built from 1979 on, a heat pump is usually a realistic option.',
      HOUSES_OLDER_OR_MIXED_AGE:
        'For single-family and terraced houses built before 1979 or in various years, a heat pump is usually a realistic option. Have the radiators and the temperature of the heating water (flow temperature) checked first.',
      APARTMENTS_FROM_1979:
        'For apartment buildings built from 1979 on, a heat pump is possible, but the building needs a closer look.',
      APARTMENTS_OLDER_OR_MIXED_AGE:
        'For apartment buildings built before 1979 or in various years, a heat pump is possible, but usually needs more planning. Have the individual case checked.',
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
    // It must say that the rules are those of MyHeatPlan, not of the city.
    ownRules:
      'MyHeatPlan derives this assessment from building type and construction period with its own rules. Single buildings in the block may differ.',
  },
  // Geothermal use at a Berlin address (US-305). No text may say that a permit exists.
  geothermal: {
    title: 'Geothermal energy',
    canBePermitted: 'Can be permitted in principle',
    notPermitted: "Not permitted according to the city's data",
    // Visible together with the sentence about the authority.
    limits: {
      NOT_PERMITTED:
        'The address is in a water protection area, so a ground-source heat pump is not an option. Air-source heat pumps are not affected by this.',
      NO_FURTHER_MEASURES: 'The data name no special requirements for this place.',
      FIRST_BOREHOLE_SUPERVISED: 'At least the first borehole must be supervised by a geologist.',
      ALL_BOREHOLES_SUPERVISED_AND_MONITORED:
        'All boreholes must be supervised by a geologist. Their sealing must be monitored automatically and documented.',
    },
    authority: 'The water authority decides every case.',
    water: 'The data list this place as water. They have no information on geothermal energy.',
    noInformation: 'The data have no information on this. The water authority can answer questions.',
    nearestHint: 'The data have no information for this address itself. The information is for the nearest area.',
    notAPermit: 'This information is not a permit.',
    permitLink: 'Information from the city about the permit',
    failed: 'The information on geothermal energy could not be loaded. Please try again later.',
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
    // The limit stands directly next to the value.
    valueWithLimits:
      '<strong>{{value}}</strong>, calculated for a detached house. The value does not apply to larger buildings.',
    // Shares of the classes: R-040.
    meaning:
      'The higher the value, the fewer metres of borehole are needed. For most addresses in Berlin it is between 30 and 40.',
    basis:
      'Basis: two boreholes of 100 metres each, for heating and hot water, borehole data from 2018. The permitted drilling depth may be lower. The value does not replace planning by a specialist company.',
    noInformation: 'The data have no information on this.',
  },
  // Solar potential of the building at the address (US-306), calculated by the city. The unit kWp is documented for
  // Hamburg (R-041) and inferred for Berlin (R-039).
  solar: {
    title: 'Solar power from the roof',
    power: 'Up to {{power}}\u00a0kWp possible',
    // The answer if the data give no power.
    suitableRoof: 'Suitable roof area available',
    // Below the power. Both ends of the range can be equal for a very small roof.
    yearlyYield: {
      range: 'About {{from}} to {{to}}\u00a0kWh of electricity per year if all suitable areas are covered',
      single: 'About {{value}}\u00a0kWh of electricity per year if all suitable areas are covered',
      explanation:
        'The yield is an estimate with a range of 15\u00a0% up and down. It includes shading, but weather and equipment change it.',
    },
    // The visible line next to the answer. It must keep "estimate" and "whole building".
    area: 'Suitable roof area: about {{area}}\u00a0m², estimate for the whole building',
    wholeBuilding: 'Estimate for the whole building',
    // The roof sides of the building (US-308). The share follows the side if there are several.
    roofSides: {
      title: 'Roof sides',
      side: '{{direction}}, {{slope}}',
      ratedSide: '{{direction}}, {{slope}}: {{rating}}',
      flatSide: 'Flat, modules can be aligned',
      slope: '{{degrees}}°\u00a0slope',
      slopeRange: '{{from}}° to {{to}}°\u00a0slope',
      share: '({{percent}}\u00a0% of the power)',
      smallShare: '(less than 1\u00a0% of the power)',
      // One text for every direction and rating code of the API.
      direction: {
        NORTH: 'North',
        NORTH_EAST: 'North-east',
        EAST: 'East',
        SOUTH_EAST: 'South-east',
        SOUTH: 'South',
        SOUTH_WEST: 'South-west',
        WEST: 'West',
        NORTH_WEST: 'North-west',
      },
      rating: {
        VERY_GOOD: 'very good',
        GOOD: 'good',
        LESS_GOOD: 'less good',
      },
      ratingExplanation:
        'The rating compares the yield of a roof side with the best placed roof side in the city: from 90\u00a0% very good, from 75\u00a0% good. The limits are set by MyHeatPlan.',
    },
    powerUnit: 'kWp (kilowatt peak) is the maximum output of the system in full sun.',
    // One text for every note code of the API.
    note: {
      AREA_CONTRADICTS_POWER:
        'The city states a roof area for this building that does not match the possible power. The area is therefore not shown here. The power in kWp is as stated in the data of the city.',
    },
    building:
      'The value covers all house numbers of the building, but no garages and outbuildings. It does not replace an inspection of the roof.',
    noSuitableRoof: 'The data show no suitable roof area for this building.',
    noInformation:
      'The data have no information for this address, for example because no building can be assigned to it with certainty. A specialist company can answer questions.',
    monument:
      'The data mark the building as a monument. Check a solar installation with the monument authority first.',
    estimate: 'This is a calculated estimate. It does not replace an inspection of the roof.',
    calculatorLink: {
      BERLIN: 'Continue in the solar calculator of the city of Berlin',
      HAMBURG: 'Continue in the solar calculator of the city of Hamburg',
    },
    failed: 'The information on the solar potential could not be loaded. Please try again later.',
  },
  // Source of a shown value; its other parts are the texts of map.attribution.
  source: {
    title: 'Sources',
    // The topic starts the note, because the sources of all sections stand together.
    topic: {
      heatingToday: 'Heating today',
      heatPump: 'Heat pump',
      geothermal: 'Geothermal energy',
      groundYield: 'Heat from the ground',
      solar: 'Solar power',
    },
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
    DECENTRALISED: 'Separate heating per building',
    NO_RELEVANT_HEAT_DEMAND: 'No relevant heat demand',
    NO_INFORMATION: 'No information',
    UNKNOWN: 'Unknown value in the source data',
  },
  qualifier: {
    HIGH_SUITABILITY: 'Review area with high suitability for a heat network',
    SUITABILITY_GIVEN: 'Review area, suitable for a heat network',
    OWN_INITIATIVE_REQUIRED: 'Heat network expansion only with own initiative',
    EQUALLY_SUITED_FOR_DECENTRALISED: 'Heat network and separate heating per building equally suitable',
  },
  period: {
    between: 'Connection expected between {{from}} and {{until}}',
    from: 'Connection expected from {{from}}',
    until: 'Connection expected by {{until}}',
  },
} as const
