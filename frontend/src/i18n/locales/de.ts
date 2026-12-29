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
    introduction: 'MyHeatPlan zeigt Daten der Städte Berlin und Hamburg. Wir haben die Daten für die Anzeige bearbeitet.',
    credit: 'Quellenvermerk:',
    license: 'Lizenz:',
    group: {
      BERLIN: 'Berlin',
      HAMBURG: 'Hamburg',
      MAP: 'Karte',
    },
    content: {
      heatPlanAndBuildings: 'Wärmeplan, Gebäudetyp und Baualter',
      heatPlan: 'Wärmeplan',
      addresses: 'Adressen',
      geothermalPermission: 'Genehmigung von Erdwärme',
      solar: 'Solarstrom vom Dach',
      groundYield: 'Wärme aus dem Boden',
      heatingMix: 'Heizungsarten',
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
    unavailable: 'Die Suche ist gerade nicht erreichbar. Bitte später noch einmal versuchen.',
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
    zoomHint: 'Bitte näher heranzoomen, um die Wärmegebiete zu sehen.',
    failed: 'Die Wärmegebiete konnten nicht geladen werden.',
    noAddressNearby: 'In der Nähe dieses Ortes gibt es keine Adresse. MyHeatPlan deckt bisher nur Berlin und Hamburg ab.',
    addressFailed: 'Die Adresse konnte nicht ermittelt werden. Bitte später noch einmal versuchen.',
    period: {
      between: '{{from}}–{{until}}',
      from: 'ab {{from}}',
      until: 'bis {{until}}',
    },
  },
  result: {
    title: 'Wärmeversorgung an dieser Adresse',
    loading: 'Wird geladen …',
    failed: 'Das Ergebnis ist gerade nicht erreichbar. Bitte später noch einmal versuchen.',
    noInformation: 'Für diesen Ort enthält der Wärmeplan keine Angaben.',
    boundaryHint: 'Diese Adresse liegt an einer Gebietsgrenze. Deshalb werden auch die angrenzenden Gebiete angezeigt.',
    nearestHint: 'Diese Adresse liegt in keinem Gebiet des Wärmeplans. Angezeigt wird das nächstgelegene Gebiet.',
    relation: {
      CONTAINS: 'Gebiet dieser Adresse',
      NEAREST: 'Nächstgelegenes Gebiet',
      NEARBY: 'Angrenzendes Gebiet',
    },
  },
  heatingMix: {
    title: 'So wird in diesem Gebiet geheizt',
    introduction: 'Anteil der Gebäude nach Art der Heizung:',
    type: {
      heatNetwork: 'Wärmenetz',
      fossil: 'Erdgas, Heizöl oder Kohle',
      electric: 'Strom, zum Beispiel Wärmepumpe oder Nachtspeicherheizung',
      biogenic: 'Holz, Pellets oder Biomethan',
      unknown: 'Heizung nicht bekannt',
    },
    share: '{{percent}}\u00a0%',
    note:
      'Die Werte beschreiben den Bestand im ganzen Gebiet, nicht das einzelne Gebäude und nicht den Wärmeplan. Die meisten Werte stammen aus dem Zensus 2022. Seitdem kann sich etwas geändert haben.',
    allUnknown: 'Für dieses Gebiet ist in den Daten nicht bekannt, wie die Gebäude heizen.',
    noInformation: 'Dazu liegen keine Informationen vor.',
    nearestHint:
      'Diese Adresse liegt in keinem Gebiet dieser Daten. Angezeigt werden die Werte des nächstgelegenen Gebiets.',
    failed: 'Die Angaben zur heutigen Heizung sind derzeit nicht verfügbar. Bitte später noch einmal versuchen.',
  },
  heatPump: {
    title: 'Wärmepumpen in diesem Gebiet',
    type: {
      GROUND_SOURCE: 'Erdwärmepumpe',
      AIR_SOURCE: 'Luftwärmepumpe',
    },
    value: '<strong>{{percent}}\u00a0% der Gebäude</strong> in diesem Gebiet könnten theoretisch damit beheizt werden.',
    usualInHamburg: 'Das ist in den meisten Gebieten Hamburgs so.',
    noInformation: 'Dazu liegen keine Informationen vor.',
    nearestHint:
      'Diese Adresse liegt in keinem Gebiet dieser Daten. Angezeigt werden die Werte des nächstgelegenen Gebiets.',
    note:
      'Die Werte sind eine theoretische Einschätzung für das ganze Gebiet, nicht für das einzelne Gebäude. Auch bei einem niedrigen Wert kann eine Wärmepumpe möglich sein. Ob sie zum Gebäude passt, klärt ein Fachbetrieb.',
    failed: 'Die Angaben zu Wärmepumpen sind derzeit nicht verfügbar. Bitte später noch einmal versuchen.',
  },
  building: {
    title: 'Gebäude in diesem Baublock',
    typeTitle: 'Gebäudetyp',
    type: {
      DETACHED_HOUSE: 'Überwiegend Einfamilienhäuser',
      TERRACED_HOUSE: 'Überwiegend Reihenhäuser',
      APARTMENT_BUILDING: 'Überwiegend Mehrfamilienhäuser',
      LARGE_APARTMENT_BUILDING: 'Überwiegend große Mehrfamilienhäuser',
      NON_RESIDENTIAL_BUILDING: 'Überwiegend Gebäude, die nicht zum Wohnen dienen',
      UNKNOWN: 'In den Daten ist der Gebäudetyp als unbekannt angegeben.',
    },
    ageTitle: 'Baujahr der Wohngebäude',
    age: {
      BEFORE_1919: 'Überwiegend vor 1919',
      FROM_1919_TO_1948: 'Überwiegend 1919 bis 1948',
      FROM_1949_TO_1978: 'Überwiegend 1949 bis 1978',
      FROM_1979_TO_1990: 'Überwiegend 1979 bis 1990',
      FROM_1991_TO_2000: 'Überwiegend 1991 bis 2000',
      FROM_2001_TO_2010: 'Überwiegend 2001 bis 2010',
      FROM_2011_TO_2019: 'Überwiegend 2011 bis 2019',
      SINCE_2020: 'Überwiegend 2020 oder später',
      MIXED: 'Verschiedene Baujahre, kein Zeitraum überwiegt',
      NO_RESIDENTIAL_BUILDINGS: 'Die Daten nennen hier keine Wohngebäude.',
    },
    noInformation: 'Dazu liegen keine Informationen vor.',
    nearestHint: 'Diese Adresse liegt in keinem Block dieser Daten. Der Wert gilt für den nächstgelegenen Block.',
    note:
      'Die Angaben beschreiben den ganzen Baublock. Einzelne Gebäude können einen anderen Typ oder ein anderes Baujahr haben.',
    failed: 'Die Angaben zu den Gebäuden sind derzeit nicht verfügbar. Bitte später noch einmal versuchen.',
  },
  heatPumpHint: {
    title: 'Einschätzung für eine Wärmepumpe',
    level: {
      GOOD_CONDITIONS: 'Gute Voraussetzungen',
      POSSIBLE: 'Möglich, genauere Prüfung nötig',
      MORE_COMPLEX: 'Möglich, aber meist aufwendiger',
    },
    noLevel: 'Keine Einschätzung möglich',
    reason: {
      HOUSES_FROM_1979:
        'Überwiegend Einfamilien- oder Reihenhäuser, ab 1979 gebaut: Eine Wärmepumpe ist hier meist eine realistische Möglichkeit.',
      HOUSES_OLDER_OR_MIXED_AGE:
        'Überwiegend Einfamilien- oder Reihenhäuser, vor 1979 oder in verschiedenen Jahren gebaut: Eine Wärmepumpe ist hier meist eine realistische Möglichkeit. Heizkörper und Vorlauftemperatur sollten zuerst geprüft werden.',
      APARTMENTS_FROM_1979:
        'Überwiegend Mehrfamilienhäuser, ab 1979 gebaut: Eine Wärmepumpe ist möglich, das Gebäude muss aber genauer geprüft werden.',
      APARTMENTS_OLDER_OR_MIXED_AGE:
        'Überwiegend Mehrfamilienhäuser, vor 1979 oder in verschiedenen Jahren gebaut: Eine Wärmepumpe ist möglich, braucht aber meist mehr Planung. Der Einzelfall sollte geprüft werden.',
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
    orientation:
      'Diese Einschätzung dient der Orientierung und ist keine Beratung. MyHeatPlan leitet sie nach eigenen Regeln aus Gebäudetyp und Baujahr ab.',
  },
  geothermal: {
    title: 'Erdwärme an dieser Adresse',
    permission: {
      NOT_PERMITTED:
        '<strong>Nach den Daten der Stadt ist Erdwärme hier nicht zulässig.</strong> Die Adresse liegt in einem Wasserschutzgebiet. Eine Erdwärmepumpe kommt deshalb nicht infrage. Luftwärmepumpen sind davon nicht betroffen.',
      NO_FURTHER_MEASURES:
        '<strong>Erdwärme kann hier grundsätzlich erlaubt werden.</strong> Die Daten nennen keine besonderen Auflagen für diesen Ort.',
      FIRST_BOREHOLE_SUPERVISED:
        '<strong>Erdwärme kann hier grundsätzlich erlaubt werden.</strong> Mindestens die erste Bohrung muss geologisch begleitet werden.',
      ALL_BOREHOLES_SUPERVISED_AND_MONITORED:
        '<strong>Erdwärme kann hier grundsätzlich erlaubt werden.</strong> Alle Bohrungen müssen geologisch begleitet werden. Die Abdichtung der Bohrungen muss automatisch überwacht und dokumentiert werden.',
      WATER: 'Die Daten führen diesen Ort als Gewässer. Zur Erdwärme liegen keine Informationen vor.',
    },
    noInformation: 'Dazu liegen keine Informationen vor.',
    nearestHint: 'Diese Adresse liegt in keinem Gebiet dieser Daten. Angezeigt wird das nächstgelegene Gebiet.',
    note: 'Die Angabe dient der Orientierung und ist keine Erlaubnis. Über jeden Fall entscheidet die Wasserbehörde.',
    permitLink: 'Informationen der Stadt zur Erlaubnis',
    failed: 'Die Angaben zur Erdwärme sind derzeit nicht verfügbar. Bitte später noch einmal versuchen.',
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
    meaning:
      'Je höher der Wert, desto weniger Bohrmeter sind für dieselbe Wärme nötig. An den meisten Adressen in Berlin liegt er zwischen 30 und 40.',
    basis:
      'Berechnet von der Stadt für ein Einfamilienhaus mit zwei Bohrungen von je 100 Metern, für Heizung und Warmwasser. Für größere Gebäude gilt der Wert nicht. Die Bohrdaten sind von 2018.',
    orientation:
      'Der Wert dient der Orientierung und ersetzt keine Planung durch einen Fachbetrieb. Die zulässige Bohrtiefe kann geringer sein.',
    noInformation: 'Dazu liegen keine Informationen vor.',
  },
  solar: {
    title: 'Solarstrom vom Dach',
    power: '<strong>Bis zu {{power}}\u00a0kWp möglich</strong>',
    area: 'Geeignete Dachfläche laut Stadt: rund {{area}}\u00a0m².',
    powerUnit: 'kWp (Kilowatt-Peak) ist die höchste Leistung der Anlage bei voller Sonne.',
    noteLink: 'Hinweis',
    note: {
      AREA_CONTRADICTS_POWER:
        'Die Stadt nennt für dieses Gebäude eine Dachfläche, die nicht zur möglichen Leistung passt. Deshalb zeigen wir die Fläche nicht an. Die Leistung in kWp steht so in den Daten der Stadt.',
    },
    building:
      'Der Wert gilt für das ganze Gebäude, auch wenn es mehrere Hausnummern hat. Garagen und Nebengebäude sind nicht enthalten.',
    noSuitableRoof: 'Die Daten nennen für dieses Gebäude keine geeignete Dachfläche.',
    noInformation:
      'Zu dieser Adresse liegen keine Informationen vor, zum Beispiel weil sich kein Gebäude sicher zuordnen lässt.',
    monument:
      'In den Daten ist das Gebäude als Denkmal gekennzeichnet. Eine Solaranlage sollte vorab mit der Denkmalbehörde geklärt werden.',
    estimate: 'Diese berechnete Schätzung ersetzt keine Beratung und keine Prüfung des Dachs.',
    calculatorLink: {
      BERLIN: 'Im Solarrechner der Stadt Berlin weiterrechnen',
      HAMBURG: 'Im Solarrechner der Stadt Hamburg weiterrechnen',
    },
    failed: 'Die Angaben zum Solarpotenzial sind derzeit nicht verfügbar. Bitte später noch einmal versuchen.',
  },
  source: {
    label: 'Quelle:',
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
        NEW_HEAT_NETWORK: 'Der Neubau eines Wärmenetzes ist geplant.',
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
      DECENTRALISED: 'Hier ist kein Wärmenetz vorgesehen. Jedes Gebäude heizt selbst.',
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
    DECENTRALISED: 'Dezentrale Versorgung (jedes Gebäude heizt selbst)',
    NO_RELEVANT_HEAT_DEMAND: 'Kein relevanter Wärmebedarf',
    NO_INFORMATION: 'Keine Angabe',
    UNKNOWN: 'Unbekannte Angabe in den Quelldaten',
  },
  qualifier: {
    HIGH_SUITABILITY: 'Prüfgebiet mit hoher Eignung für ein Wärmenetz',
    SUITABILITY_GIVEN: 'Prüfgebiet, Eignung für ein Wärmenetz gegeben',
    OWN_INITIATIVE_REQUIRED: 'Wärmenetzausbau nur mit Eigeninitiative',
    EQUALLY_SUITED_FOR_DECENTRALISED: 'Für Wärmenetz und dezentrale Versorgung gleich gut geeignet',
  },
  period: {
    between: 'Anschluss erwartet zwischen {{from}} und {{until}}',
    from: 'Anschluss erwartet ab {{from}}',
    until: 'Anschluss erwartet bis {{until}}',
  },
}
