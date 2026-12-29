import type { GeothermalPermission } from '../api/types.ts'

type Permission = NonNullable<GeothermalPermission['permission']>
type PossiblePermission = Exclude<Permission, 'NOT_PERMITTED' | 'WATER'>

/** Whether geothermal use can be permitted in principle; only then the yield of the ground is shown. */
export function canBePermitted(permission: Permission | undefined): permission is PossiblePermission {
  return permission !== undefined && permission !== 'NOT_PERMITTED' && permission !== 'WATER'
}
