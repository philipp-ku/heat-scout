import type { Translation } from './translation.ts'

export const de: Translation = {
  search: {
    label: 'Adresse',
    notFound: 'Adresse nicht gefunden. HeatScout deckt bisher nur Berlin und Hamburg ab.',
    outsideCoverage:
      'Diese Adresse liegt außerhalb von Berlin und Hamburg. HeatScout deckt bisher nur diese beiden Städte ab.',
    invalidInput: 'Bitte geben Sie Straße und Hausnummer ein.',
    unavailable: 'Die Suche ist gerade nicht erreichbar. Bitte versuchen Sie es später noch einmal.',
  },
  map: {
    attribution: {
      dataset: 'Datensatz',
      modified: 'Daten bearbeitet',
    },
    title: 'Kartenansicht',
    year: 'Jahr',
    hamburgNote:
      'Der Hamburger Wärmeplan macht nur für {{year}} eine Aussage. In anderen Jahren ist Hamburg schraffiert.',
    legend: 'Legende',
    marker: 'Ausgewählte Adresse',
    zoomHint: 'Bitte zoomen Sie näher heran, um die Wärmegebiete zu sehen.',
    failed: 'Die Wärmegebiete konnten nicht geladen werden.',
    period: {
      between: '{{from}}–{{until}}',
      from: 'ab {{from}}',
      until: 'bis {{until}}',
    },
  },
  result: {
    title: 'Wärmeversorgung an dieser Adresse',
    loading: 'Wird geladen …',
    failed: 'Das Ergebnis ist gerade nicht erreichbar. Bitte versuchen Sie es später noch einmal.',
    noInformation: 'Für diesen Ort enthält der Wärmeplan keine Angaben.',
    boundaryHint: 'Ihre Adresse liegt an einer Gebietsgrenze. Deshalb werden auch die angrenzenden Gebiete angezeigt.',
    nearestHint: 'Ihre Adresse liegt in keinem Gebiet des Wärmeplans. Angezeigt wird das nächstgelegene Gebiet.',
    relation: {
      CONTAINS: 'Gebiet Ihrer Adresse',
      NEAREST: 'Nächstgelegenes Gebiet',
      NEARBY: 'Angrenzendes Gebiet',
    },
    headline: 'Ziel {{year}}: {{category}}',
    targetYear: '{{year}} (Ziel)',
    uncoveredNote: 'Für {{years}} macht der Wärmeplan keine Aussage.',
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
  networkKind: {
    DISTRICT_HEATING_EXTENSION: 'Erweiterung des Fernwärmenetzes',
    NEW_HEAT_NETWORK: 'Neubau eines Wärmenetzes',
  },
}
