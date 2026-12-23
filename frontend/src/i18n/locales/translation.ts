import type { en } from './en.ts'

/**
 * Shape of a translated catalog: the keys of the English source catalog with every text widened
 * to `string`, so a missing or an extra key is a type error (ADR-0014).
 */
export type Translation<T = typeof en> = {
  readonly [K in keyof T]: T[K] extends string ? string : Translation<T[K]>
}
