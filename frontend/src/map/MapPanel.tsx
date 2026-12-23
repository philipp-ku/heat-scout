import { type CSSProperties, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { categoryKey } from '../result/statementText.ts'
import { BASE_YEARS, type BaseYear, HAMBURG_BASE_YEAR } from './baseYears.ts'
import { CATEGORY_STYLES, type Category, type CategoryStyle } from './categoryStyles.ts'
import type { City } from './heatPlans.ts'
import { hatchGradient } from './hatchPattern.ts'
import { SMALL_VIEWPORT_QUERY } from './layout.ts'
import './MapPanel.css'

const CATEGORIES = Object.keys(CATEGORY_STYLES) as Category[]

interface MapPanelProps {
  // STUB (#96): `city` and `onCityChange` are ignored; both become required.
  readonly city?: City
  readonly onCityChange?: (city: City) => void
  readonly baseYear: BaseYear
  readonly onBaseYearChange: (year: BaseYear) => void
}

/** Controls and explains the map: year selector and legend. */
export function MapPanel({ baseYear, onBaseYearChange }: MapPanelProps) {
  const { t } = useTranslation()
  return (
    <section className="map-panel" aria-label={t('map.title')}>
      <YearSelector baseYear={baseYear} onBaseYearChange={onBaseYearChange} />
      {baseYear !== HAMBURG_BASE_YEAR && (
        <p className="map-panel__note">{t('map.hamburgNote', { year: HAMBURG_BASE_YEAR })}</p>
      )}
      <Legend />
    </section>
  )
}

function YearSelector({ baseYear, onBaseYearChange }: MapPanelProps) {
  const { t } = useTranslation()
  return (
    <fieldset className="year-selector">
      <legend className="year-selector__title">{t('map.year')}</legend>
      <div className="year-selector__years">
        {BASE_YEARS.map((year) => (
          <label key={year} className="year-selector__year">
            <input
              type="radio"
              name="base-year"
              className="year-selector__input"
              checked={year === baseYear}
              onChange={() => onBaseYearChange(year)}
            />
            <span className="year-selector__text">{year}</span>
          </label>
        ))}
      </div>
    </fieldset>
  )
}

function Legend() {
  const { t } = useTranslation()
  const [isOpenAtFirst] = useState(() => !window.matchMedia(SMALL_VIEWPORT_QUERY).matches)
  return (
    <details open={isOpenAtFirst} className="map-legend">
      <summary className="map-legend__title">{t('map.legend')}</summary>
      <ul className="map-legend__entries">
        {CATEGORIES.map((category) => (
          <li key={category} className="map-legend__entry">
            <span className="map-legend__swatch">
              <span className="map-legend__fill" style={fillStyle(CATEGORY_STYLES[category])} />
            </span>
            {t(categoryKey(category))}
          </li>
        ))}
      </ul>
    </details>
  )
}

function fillStyle(style: CategoryStyle): CSSProperties {
  return style.kind === 'solid'
    ? { backgroundColor: style.color, opacity: style.opacity }
    : { backgroundImage: hatchGradient() }
}
