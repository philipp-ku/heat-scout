interface CatalogText {
  key: string
  text: string
}

/** Collects all texts of a message catalog with their key paths, e.g. "search.label". */
export function textsOf(node: unknown, key = ''): CatalogText[] {
  if (typeof node === 'string') {
    return [{ key, text: node }]
  }
  if (typeof node !== 'object' || node === null) {
    throw new Error(`Unexpected value in the catalog at "${key}"`)
  }
  return Object.entries(node).flatMap(([name, child]) => textsOf(child, key === '' ? name : `${key}.${name}`))
}
