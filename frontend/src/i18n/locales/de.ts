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
  },
}
