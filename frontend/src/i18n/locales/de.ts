import type { Translation } from './translation.ts'

export const de: Translation = {
  disclaimer: 'MyHeatPlan dient nur der Orientierung und ersetzt keine fachliche Beratung.',
  introduction: {
    question: 'Fernwärme oder Wärmepumpe?',
    answer: 'Der Wärmeplan auf einen Blick.',
    text: 'MyHeatPlan zeigt für Adressen in Berlin und Hamburg, ob und ab wann ein Wärmenetz geplant ist und was zu Wärmepumpen bekannt ist.',
  },
  sourcesPage: {
    title: 'Datenquellen',
    back: 'Zurück zur Karte',
    introduction: 'MyHeatPlan zeigt Daten der Städte Berlin und Hamburg. Die Daten sind für die Anzeige bearbeitet.',
    credit: 'Quellenvermerk:',
    license: 'Lizenz:',
    group: {
      BERLIN: 'Berlin',
      HAMBURG: 'Hamburg',
      MAP: 'Karte',
    },
    content: {
      heatPlanAndBuildings: 'Wärmeplan, Gebäudetyp und Baujahr',
      heatPlan: 'Wärmeplan',
      addresses: 'Adressen',
      geothermalPermission: 'Erlaubnis für Erdwärme',
      solar: 'Solarstrom vom Dach',
      groundYield: 'Wärme aus dem Boden',
      heatingMix: 'Heizungen heute',
      heatPumpPotential: 'Potenzial für Wärmepumpen',
      baseMap: 'Hintergrundkarte',
    },
    baseMapOwner: 'OpenStreetMap-Mitwirkende, aufbereitet von Protomaps',
  },
  search: {
    label: 'Adresse',
    notFound: 'Adresse nicht gefunden. MyHeatPlan deckt bisher nur Berlin und Hamburg ab.',
    outsideCoverage:
      'Diese Adresse liegt außerhalb von Berlin und Hamburg. MyHeatPlan deckt bisher nur diese beiden Städte ab.',
    invalidInput: 'Bitte Straße und Hausnummer eingeben.',
    unavailable: 'Die Suche funktioniert gerade nicht. Bitte später noch einmal versuchen.',
  },
  map: {
    attribution: {
      dataset: 'Datensatz',
      modified: 'Daten bearbeitet',
    },
    title: 'Kartenansicht',
    heatPlan: 'Wärmeplan',
    city: {
      BERLIN: 'Berlin',
      HAMBURG: 'Hamburg',
    },
    year: 'Jahr',
    legend: 'Legende',
    marker: 'Ausgewählte Adresse',
    zoomHint: 'Bitte näher heranzoomen, um die Gebiete des Wärmeplans zu sehen.',
    failed:
      'Die Gebiete des Wärmeplans konnten nicht geladen werden. Bitte die Karte bewegen oder es später noch einmal versuchen.',
    noAddressNearby: 'In der Nähe dieses Ortes gibt es keine Adresse. MyHeatPlan deckt bisher nur Berlin und Hamburg ab.',
    addressFailed: 'Die Adresse konnte nicht ermittelt werden. Bitte später noch einmal versuchen.',
    period: {
      between: '{{from}}–{{until}}',
      from: 'ab {{from}}',
      until: 'bis {{until}}',
    },
  },
  result: {
    heading: 'Ergebnis für {{address}}',
    tabs: { label: 'Themen', heat: 'Wärme', photovoltaics: 'Photovoltaik' },
    title: 'Wärmeversorgung',
    loading: 'Wird geladen …',
    failed: 'Die Angaben zur Wärmeversorgung konnten nicht geladen werden. Bitte später noch einmal versuchen.',
    noInformation: 'Für diesen Ort enthält der Wärmeplan keine Angabe. Die Karte zeigt die Gebiete in der Nähe.',
    boundaryHint: 'Diese Adresse liegt an einer Gebietsgrenze. Deshalb werden auch die angrenzenden Gebiete angezeigt.',
    nearestHint: 'Diese Adresse liegt in keinem Gebiet des Wärmeplans. Angezeigt wird das nächstgelegene Gebiet.',
    relation: {
      CONTAINS: 'Gebiet dieser Adresse',
      NEAREST: 'Nächstgelegenes Gebiet',
      NEARBY: 'Angrenzendes Gebiet',
    },
  },
  heatingMix: {
    title: 'Heizungen heute',
    limits: 'Anteil der Gebäude im ganzen Gebiet, meist Stand 2022',
    unknownShare: 'Bei {{percent}}\u00a0% der Gebäude ist die Heizung nicht bekannt.',
    type: {
      heatNetwork: 'Wärmenetz',
      fossil: 'Erdgas, Heizöl oder Kohle',
      electric: 'Strom, zum Beispiel Wärmepumpe oder Nachtspeicherheizung',
      biogenic: 'Holz, Pellets oder Biomethan',
      unknown: 'Heizung nicht bekannt',
    },
    share: '{{percent}}\u00a0%',
    note:
      'Die Werte beschreiben den Bestand, nicht den Wärmeplan und nicht das einzelne Gebäude. Die meisten stammen aus dem Zensus 2022. Seitdem kann sich etwas geändert haben.',
    allUnknown: 'Für dieses Gebiet ist in den Daten nicht bekannt, wie die Gebäude heizen.',
    noInformation: 'Dazu enthalten die Daten keine Angabe.',
    nearestHint:
      'Für diese Adresse selbst enthalten die Daten keine Angabe. Die Werte gelten für das nächstgelegene Gebiet.',
    failed: 'Die Angaben zu den Heizungen heute konnten nicht geladen werden. Bitte später noch einmal versuchen.',
  },
  heatPump: {
    title: 'Wärmepumpe',
    airSource: 'Luft: {{percent}}\u00a0% der Gebäude',
    groundSource: 'Erdwärme: {{percent}}\u00a0% der Gebäude',
    noAirSource: 'Luft: keine Angabe',
    noGroundSource: 'Erdwärme: keine Angabe',
    limits: 'So viele Gebäude im Gebiet könnten theoretisch damit beheizt werden.',
    usualInHamburg: '100\u00a0% bei Luftwärmepumpen gelten in den meisten Gebieten Hamburgs.',
    note:
      'Der Wert gilt nicht für das einzelne Gebäude. Auch bei einem niedrigen Wert kann eine Wärmepumpe möglich sein. Ob sie zum Gebäude passt, klärt ein Fachbetrieb.',
    noInformation:
      'Dazu enthalten die Daten keine Angabe. Ob eine Wärmepumpe zum Gebäude passt, klärt ein Fachbetrieb.',
    nearestHint:
      'Für diese Adresse selbst enthalten die Daten keine Angabe. Die Werte gelten für das nächstgelegene Gebiet.',
    failed: 'Die Angaben zu Wärmepumpen konnten nicht geladen werden. Bitte später noch einmal versuchen.',
  },
  building: {
    block: 'Im Baublock: {{type}}, {{age}}',
    type: {
      DETACHED_HOUSE: 'überwiegend Einfamilienhäuser',
      TERRACED_HOUSE: 'überwiegend Reihenhäuser',
      APARTMENT_BUILDING: 'überwiegend Mehrfamilienhäuser',
      LARGE_APARTMENT_BUILDING: 'überwiegend große Mehrfamilienhäuser',
      NON_RESIDENTIAL_BUILDING: 'überwiegend Gebäude, die nicht zum Wohnen dienen',
      UNKNOWN: 'Gebäudetyp laut Daten unbekannt',
    },
    noType: 'keine Angabe zum Gebäudetyp',
    age: {
      BEFORE_1919: 'Wohngebäude überwiegend vor 1919',
      FROM_1919_TO_1948: 'Wohngebäude überwiegend 1919 bis 1948',
      FROM_1949_TO_1978: 'Wohngebäude überwiegend 1949 bis 1978',
      FROM_1979_TO_1990: 'Wohngebäude überwiegend 1979 bis 1990',
      FROM_1991_TO_2000: 'Wohngebäude überwiegend 1991 bis 2000',
      FROM_2001_TO_2010: 'Wohngebäude überwiegend 2001 bis 2010',
      FROM_2011_TO_2019: 'Wohngebäude überwiegend 2011 bis 2019',
      SINCE_2020: 'Wohngebäude überwiegend 2020 oder später',
      MIXED: 'Wohngebäude aus verschiedenen Jahren, kein Zeitraum überwiegt',
      NO_RESIDENTIAL_BUILDINGS: 'laut Daten keine Wohngebäude',
    },
    noAge: 'keine Angabe zum Baujahr',
    nearestHint: {
      all:
        'Für diese Adresse selbst enthalten die Daten keine Angabe. Die Angaben gelten für den nächstgelegenen Baublock.',
      type: 'Der Gebäudetyp gilt für den nächstgelegenen Baublock.',
      age: 'Das Baujahr gilt für den nächstgelegenen Baublock.',
    },
  },
  heatPumpHint: {
    level: {
      GOOD_CONDITIONS: 'Gute Voraussetzungen',
      POSSIBLE: 'Möglich, genauere Prüfung nötig',
      MORE_COMPLEX: 'Möglich, aber meist aufwendiger',
    },
    noLevel: 'Keine Einschätzung möglich',
    reason: {
      HOUSES_FROM_1979:
        'Bei Einfamilien- und Reihenhäusern ab 1979 ist eine Wärmepumpe meist eine realistische Möglichkeit.',
      HOUSES_OLDER_OR_MIXED_AGE:
        'Bei Einfamilien- und Reihenhäusern, die vor 1979 oder in verschiedenen Jahren gebaut wurden, ist eine Wärmepumpe meist eine realistische Möglichkeit. Zuerst sollten die Heizkörper und die Temperatur des Heizwassers (Vorlauftemperatur) geprüft werden.',
      APARTMENTS_FROM_1979:
        'Bei Mehrfamilienhäusern ab 1979 ist eine Wärmepumpe möglich, das Gebäude muss aber genauer geprüft werden.',
      APARTMENTS_OLDER_OR_MIXED_AGE:
        'Bei Mehrfamilienhäusern, die vor 1979 oder in verschiedenen Jahren gebaut wurden, ist eine Wärmepumpe möglich, braucht aber meist mehr Planung. Der Einzelfall sollte geprüft werden.',
      NON_RESIDENTIAL_BUILDINGS:
        'Hier stehen überwiegend Gebäude, die nicht zum Wohnen dienen. Für sie lässt sich aus diesen Daten keine Einschätzung ableiten.',
      BUILDING_TYPE_UNKNOWN: 'Der Gebäudetyp ist nicht bekannt. Ohne ihn ist keine Einschätzung möglich.',
      BUILDING_AGE_UNKNOWN:
        'Das Baujahr der Wohngebäude ist nicht bekannt. Ohne diese Angabe ist keine Einschätzung möglich.',
    },
    notUnsuitable: 'Das heißt nicht, dass eine Wärmepumpe ungeeignet ist.',
    heatNetwork: {
      existing: 'Auch ein Anschluss an das vorhandene Wärmenetz kann eine Alternative sein.',
      planned: 'Auch ein Anschluss an das geplante Wärmenetz kann eine Alternative sein.',
    },
    ownRules:
      'MyHeatPlan leitet die Einschätzung nach eigenen Regeln aus Gebäudetyp und Baujahr ab. Einzelne Gebäude im Baublock können abweichen.',
  },
  geothermal: {
    title: 'Erdwärme',
    canBePermitted: 'Kann grundsätzlich erlaubt werden',
    notPermitted: 'Nach den Daten der Stadt nicht zulässig',
    limits: {
      NOT_PERMITTED:
        'Die Adresse liegt in einem Wasserschutzgebiet. Eine Erdwärmepumpe kommt deshalb nicht infrage. Luftwärmepumpen sind davon nicht betroffen.',
      NO_FURTHER_MEASURES: 'Die Daten nennen keine besonderen Auflagen für diesen Ort.',
      FIRST_BOREHOLE_SUPERVISED:
        'Mindestens die erste Bohrung muss von einer Fachperson für Geologie begleitet werden.',
      ALL_BOREHOLES_SUPERVISED_AND_MONITORED:
        'Alle Bohrungen müssen von einer Fachperson für Geologie begleitet werden. Die Abdichtung der Bohrungen muss automatisch überwacht und dokumentiert werden.',
    },
    authority: 'Über jeden Fall entscheidet die Wasserbehörde.',
    water: 'Die Daten führen diesen Ort als Gewässer. Zur Erdwärme enthalten sie keine Angabe.',
    noInformation: 'Dazu enthalten die Daten keine Angabe. Auskunft gibt die Wasserbehörde.',
    nearestHint:
      'Für diese Adresse selbst enthalten die Daten keine Angabe. Die Angabe gilt für das nächstgelegene Gebiet.',
    notAPermit: 'Die Angabe ist keine Erlaubnis.',
    permitLink: 'Informationen der Stadt zur Erlaubnis',
    failed: 'Die Angaben zur Erdwärme konnten nicht geladen werden. Bitte später noch einmal versuchen.',
  },
  groundYield: {
    title: 'Wärme aus dem Boden',
    value: {
      UP_TO_25: 'Bis 25 Watt pro Meter Bohrung',
      FROM_25_TO_30: 'Über 25 bis 30 Watt pro Meter Bohrung',
      FROM_30_TO_35: 'Über 30 bis 35 Watt pro Meter Bohrung',
      FROM_35_TO_40: 'Über 35 bis 40 Watt pro Meter Bohrung',
      FROM_40_TO_45: 'Über 40 bis 45 Watt pro Meter Bohrung',
      ABOVE_45: 'Über 45 Watt pro Meter Bohrung',
    },
    valueWithLimits:
      '<strong>{{value}}</strong>, berechnet für ein Einfamilienhaus. Für größere Gebäude gilt der Wert nicht.',
    meaning:
      'Je höher der Wert, desto weniger Bohrmeter sind nötig. An den meisten Adressen in Berlin liegt er zwischen 30 und 40.',
    basis:
      'Grundlage: zwei Bohrungen von je 100 Metern, für Heizung und Warmwasser, Bohrdaten von 2018. Die zulässige Bohrtiefe kann geringer sein. Der Wert ersetzt keine Planung durch einen Fachbetrieb.',
    noInformation: 'Dazu enthalten die Daten keine Angabe.',
  },
  solar: {
    title: 'Solarstrom vom Dach',
    power: 'Bis zu {{power}}\u00a0kWp möglich',
    suitableRoof: 'Geeignete Dachfläche vorhanden',
    yearlyYield: {
      range: 'Etwa {{from}} bis {{to}}\u00a0kWh Strom im Jahr, wenn alle geeigneten Flächen belegt sind',
      single: 'Etwa {{value}}\u00a0kWh Strom im Jahr, wenn alle geeigneten Flächen belegt sind',
      explanation:
        'Der Ertrag ist eine Schätzung mit einer Spanne von 15\u00a0% nach oben und unten. Verschattung ist enthalten, aber Wetter und Anlage verändern ihn.',
    },
    area: 'Geeignete Dachfläche: rund {{area}}\u00a0m², Schätzung für das ganze Gebäude',
    wholeBuilding: 'Schätzung für das ganze Gebäude',
    roofSides: {
      title: 'Dachseiten',
      side: '{{direction}}, {{slope}}',
      ratedSide: '{{direction}}, {{slope}}: {{rating}}',
      flatSide: 'Flach, Module lassen sich ausrichten',
      slope: '{{degrees}}°\u00a0geneigt',
      slopeRange: '{{from}}° bis {{to}}°\u00a0geneigt',
      share: '({{percent}}\u00a0% der Leistung)',
      smallShare: '(weniger als 1\u00a0% der Leistung)',
      direction: {
        NORTH: 'Nord',
        NORTH_EAST: 'Nordost',
        EAST: 'Ost',
        SOUTH_EAST: 'Südost',
        SOUTH: 'Süd',
        SOUTH_WEST: 'Südwest',
        WEST: 'West',
        NORTH_WEST: 'Nordwest',
      },
      rating: {
        VERY_GOOD: 'sehr günstig',
        GOOD: 'günstig',
        LESS_GOOD: 'weniger günstig',
      },
      ratingExplanation:
        'Die Bewertung vergleicht den Ertrag einer Dachseite mit der am besten gelegenen Dachseite der Stadt: ab 90\u00a0% sehr günstig, ab 75\u00a0% günstig. Die Grenzen legt MyHeatPlan fest.',
    },
    powerUnit: 'kWp (Kilowatt-Peak) ist die höchste Leistung der Anlage bei voller Sonne.',
    note: {
      AREA_CONTRADICTS_POWER:
        'Die Stadt nennt für dieses Gebäude eine Dachfläche, die nicht zur möglichen Leistung passt. Deshalb wird die Fläche hier nicht angezeigt. Die Leistung in kWp steht so in den Daten der Stadt.',
    },
    building:
      'Der Wert umfasst alle Hausnummern des Gebäudes, aber keine Garagen und Nebengebäude. Er ersetzt keine Prüfung des Dachs.',
    noSuitableRoof: 'Die Daten nennen für dieses Gebäude keine geeignete Dachfläche.',
    noInformation:
      'Zu dieser Adresse enthalten die Daten keine Angabe, zum Beispiel weil sich kein Gebäude sicher zuordnen lässt. Auskunft gibt ein Fachbetrieb.',
    monument:
      'In den Daten ist das Gebäude als Denkmal gekennzeichnet. Eine Solaranlage sollte vorab mit der Denkmalbehörde geklärt werden.',
    estimate: 'Diese berechnete Schätzung ersetzt keine Prüfung des Dachs.',
    calculatorLink: {
      BERLIN: 'Im Solarrechner der Stadt Berlin weiterrechnen',
      HAMBURG: 'Im Solarrechner der Stadt Hamburg weiterrechnen',
    },
    failed: 'Die Angaben zum Solarpotenzial konnten nicht geladen werden. Bitte später noch einmal versuchen.',
  },
  source: {
    title: 'Quellen',
    topic: {
      heatingToday: 'Heizungen heute',
      heatPump: 'Wärmepumpe',
      geothermal: 'Erdwärme',
      groundYield: 'Wärme aus dem Boden',
      solar: 'Solarstrom',
    },
    date: {
      IMPORT_DATE: 'Daten abgerufen am {{date}}.',
      REVISION_DATE: 'Datenstand: {{date}}.',
    },
  },
  summary: {
    asOf: 'Stand {{year}}:',
    since: 'Ab {{year}}:',
    lead: {
      existing: {
        BERLIN: 'In diesem Gebiet gibt es bereits ein Wärmenetz (Fernwärme).',
        HAMBURG: 'In diesem Gebiet gibt es bereits ein Wärmenetz (Fernwärme, Nahwärme oder kalte Nahwärme).',
      },
      planned: {
        DISTRICT_HEATING_EXTENSION: 'Eine Erweiterung des Fernwärmenetzes ist geplant.',
        NEW_HEAT_NETWORK: 'Ein neues Wärmenetz ist geplant.',
        unspecified: 'Ein Wärmenetz ist geplant.',
      },
      period: {
        between: 'Anschluss erwartet zwischen {{from}} und {{until}}.',
        from: 'Anschluss erwartet ab {{from}}.',
        until: 'Anschluss erwartet bis {{until}}.',
      },
      possible: {
        HIGH_SUITABILITY:
          'Ein Wärmenetz ist möglich, aber nicht geplant. Das Gebiet ist dafür gut geeignet und soll geprüft werden.',
        SUITABILITY_GIVEN:
          'Ein Wärmenetz ist möglich, aber nicht geplant. Das Gebiet ist dafür geeignet und soll geprüft werden.',
        OWN_INITIATIVE_REQUIRED: 'Ein Wärmenetz ist nur mit Eigeninitiative möglich.',
        EQUALLY_SUITED_FOR_DECENTRALISED:
          'Ein Wärmenetz und eine eigene Heizung je Gebäude sind hier gleich gut geeignet.',
        unspecified: 'Ein Wärmenetz ist möglich, aber nicht geplant.',
      },
      DECENTRALISED: 'Hier ist kein Wärmenetz vorgesehen. Jedes Gebäude hat eine eigene Heizung.',
      NO_RELEVANT_HEAT_DEMAND: 'Für dieses Gebiet nennt der Wärmeplan keinen relevanten Wärmebedarf.',
      NO_INFORMATION: 'Für dieses Gebiet enthält der Wärmeplan keine Angabe.',
      UNKNOWN: 'Die Angabe des Wärmeplans für dieses Gebiet ist MyHeatPlan nicht bekannt.',
    },
    note: {
      validity: 'Laut Wärmeplan gilt das von {{from}} bis {{until}}.',
      connection: 'Ob das Gebäude angeschlossen ist, sagt der Wärmeplan nicht.',
      hamburgTarget:
        'Der Hamburger Wärmeplan beschreibt nur das Zieljahr {{year}}. Für andere Jahre macht er keine Aussage.',
    },
  },
  category: {
    HEAT_NETWORK_EXISTING: 'Wärmenetz vorhanden',
    HEAT_NETWORK_PLANNED: 'Wärmenetz geplant',
    HEAT_NETWORK_POSSIBLE: 'Wärmenetz möglich',
    DECENTRALISED: 'Eigene Heizung je Gebäude',
    NO_RELEVANT_HEAT_DEMAND: 'Kein relevanter Wärmebedarf',
    NO_INFORMATION: 'Keine Angabe',
    UNKNOWN: 'Unbekannte Angabe in den Quelldaten',
  },
  qualifier: {
    HIGH_SUITABILITY: 'Prüfgebiet mit hoher Eignung für ein Wärmenetz',
    SUITABILITY_GIVEN: 'Prüfgebiet, Eignung für ein Wärmenetz gegeben',
    OWN_INITIATIVE_REQUIRED: 'Wärmenetzausbau nur mit Eigeninitiative',
    EQUALLY_SUITED_FOR_DECENTRALISED: 'Wärmenetz und eigene Heizung je Gebäude gleich gut geeignet',
  },
  period: {
    between: 'Anschluss erwartet zwischen {{from}} und {{until}}',
    from: 'Anschluss erwartet ab {{from}}',
    until: 'Anschluss erwartet bis {{until}}',
  },
}
