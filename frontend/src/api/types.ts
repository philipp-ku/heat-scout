// Names for the API types generated from api/openapi.json (ADR-0013). No hand-written copies.
import type { components } from './schema.d.ts'

type Schemas = components['schemas']

export type AddressSearchRequest = Schemas['AddressSearchRequest']
export type AddressSearchResponse = Schemas['AddressSearchResponse']
export type FoundAddress = Schemas['FoundAddressResponse']
