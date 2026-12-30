import type { TFunction } from 'i18next'
import { useTranslation } from 'react-i18next'
import type { RoofSideGroup } from '../api/types.ts'
import { hasKnownDirections, knownRatingOf } from './roofSideCodes.ts'

interface RoofSidesProps {
  readonly groups: readonly RoofSideGroup[]
}

/** The roof sides of a building, grouped by direction, in the order of the API. */
export function RoofSides({ groups }: RoofSidesProps) {
  const { t, i18n } = useTranslation()
  if (!hasKnownDirections(groups, i18n)) {
    return null
  }
  return (
    <div className="roof-sides">
      <h3 className="roof-sides__title">{t('solar.roofSides.title')}</h3>
      <ul className="roof-sides__list">
        {groups.map((group) => (
          <li key={group.direction ?? 'FLAT'}>
            {sideText(group, knownRatingOf(group, i18n), t)}
            {groups.length > 1 && (
              <>
                {' '}
                <span className="roof-sides__share">{shareText(group.powerSharePercent, t)}</span>
              </>
            )}
          </li>
        ))}
      </ul>
    </div>
  )
}

function sideText(group: RoofSideGroup, rating: RoofSideGroup['rating'], t: TFunction): string {
  if (group.direction === undefined) {
    return t('solar.roofSides.flatSide')
  }
  const direction = t(`solar.roofSides.direction.${group.direction}`)
  const slope = slopeText(group, t)
  return rating === undefined
    ? t('solar.roofSides.side', { direction, slope })
    : t('solar.roofSides.ratedSide', { direction, slope, rating: t(`solar.roofSides.rating.${rating}`) })
}

function slopeText({ slopeFromDegrees: from, slopeToDegrees: to }: RoofSideGroup, t: TFunction): string {
  return from === to
    ? t('solar.roofSides.slope', { degrees: from })
    : t('solar.roofSides.slopeRange', { from, to })
}

/** The API gives 0 for every share below 1 percent. */
function shareText(percent: number, t: TFunction): string {
  return percent === 0 ? t('solar.roofSides.smallShare') : t('solar.roofSides.share', { percent })
}
