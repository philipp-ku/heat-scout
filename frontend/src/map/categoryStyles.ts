// STUB (#77, test-writer): only what the tests need to compile. Replaced by the implementer.
import type { SupplyStatement } from '../api/types.ts'

type Category = SupplyStatement['category']

export type CategoryStyle =
  | { readonly kind: 'solid'; readonly color: string; readonly opacity: number }
  | { readonly kind: 'hatched' }

export const CATEGORY_STYLES = {} as Readonly<Record<Category, CategoryStyle>>
