import { type CSSProperties, useId, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { categoryKey } from '../result/statementText.ts'
import { CATEGORY_STYLES, type Category, type CategoryStyle } from './categoryStyles.ts'
import { hatchGradient } from './hatchPattern.ts'
import { type BaseYear, type City, HEAT_PLANS } from './heatPlans.ts'
import { SMALL_VIEWPORT_QUERY } from './layout.ts'
import './MapPanel.css'

const CATEGORIES = Object.keys(CATEGORY_STYLES) as Category[]
const CITIES = Object.keys(HEAT_PLANS) as City[]

interface PlanSelectorProps {
  readonly city: City
  readonly onCityChange: (city: City) => void
}

interface YearSelectorProps {
  readonly years: readonly BaseYear[]
  readonly baseYear: BaseYear
  readonly onBaseYearChange: (year: BaseYear) => void
}

type MapPanelProps = PlanSelectorProps & Omit<YearSelectorProps, 'years'>

/** Controls and explains the map: selectors of heat plan and year, and the legend. */
export function MapPanel({ city, onCityChange, baseYear, onBaseYearChange }: MapPanelProps) {
  const { t } = useTranslation()
  return (
    <section className="map-panel" aria-label={t('map.title')}>
      <PlanSelector city={city} onCityChange={onCityChange} />
      <YearSelector years={HEAT_PLANS[city].years} baseYear={baseYear} onBaseYearChange={onBaseYearChange} />
      <Legend />
    </section>
  )
}

function PlanSelector({ city, onCityChange }: PlanSelectorProps) {
  const { t } = useTranslation()
  const selectId = useId()
  return (
    <div className="plan-selector">
      <label className="plan-selector__label" htmlFor={selectId}>
        {t('map.heatPlan')}
      </label>
      <select
        id={selectId}
        className="plan-selector__select"
        value={city}
        onChange={(event) => onCityChange(event.target.value as City)}
      >
        {CITIES.map((option) => (
          <option key={option} value={option}>
            {t(`map.city.${option}`)}
          </option>
        ))}
      </select>
    </div>
  )
}

function YearSelector({ years, baseYear, onBaseYearChange }: YearSelectorProps) {
  const { t } = useTranslation()
  return (
    <fieldset className="year-selector">
      <legend className="year-selector__title">{t('map.year')}</legend>
      <div className="year-selector__years">
        {years.map((year) => (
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
