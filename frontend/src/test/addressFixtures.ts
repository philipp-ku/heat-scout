// Test data for the address search: addresses and API answers shaped like the generated
// OpenAPI types (ADR-0013), so a change of the API contract breaks the type check of the tests.
import type { AddressSearchResponse, FoundAddress, NearestAddressResponse } from '../api/types.ts'

export const torstrasse1: FoundAddress = {
  city: 'BERLIN',
  district: 'Mitte',
  formatted: 'Torstraße 1, 10119 Berlin',
  houseNumber: 1,
  location: { type: 'Point', coordinates: [13.4106, 52.5291] },
  postcode: '10119',
  street: 'Torstraße',
}

export const torstrasse11: FoundAddress = {
  city: 'BERLIN',
  district: 'Mitte',
  formatted: 'Torstraße 11, 10119 Berlin',
  houseNumber: 11,
  location: { type: 'Point', coordinates: [13.4098, 52.5293] },
  postcode: '10119',
  street: 'Torstraße',
}

export const jungfernstieg1: FoundAddress = {
  city: 'HAMBURG',
  district: 'Neustadt',
  formatted: 'Jungfernstieg 1, 20095 Hamburg',
  houseNumber: 1,
  location: { type: 'Point', coordinates: [9.9937, 53.5527] },
  postcode: '20095',
  street: 'Jungfernstieg',
}

export const jungfernstieg7: FoundAddress = {
  city: 'HAMBURG',
  district: 'Neustadt',
  formatted: 'Jungfernstieg 7, 20354 Hamburg',
  houseNumber: 7,
  location: { type: 'Point', coordinates: [9.9921, 53.5533] },
  postcode: '20354',
  street: 'Jungfernstieg',
}

export const candidatesResponse: AddressSearchResponse = {
  result: 'CANDIDATES',
  addresses: [torstrasse1, torstrasse11],
}

export const matchResponse: AddressSearchResponse = {
  result: 'MATCH',
  addresses: [jungfernstieg1],
}

export const notFoundResponse: AddressSearchResponse = {
  result: 'NOT_FOUND',
  addresses: [],
}

export const outsideCoverageResponse: AddressSearchResponse = {
  result: 'OUTSIDE_COVERAGE',
  addresses: [],
}

/** The answer to a place with an address nearby. */
export function foundNearby(address: FoundAddress): NearestAddressResponse {
  return { result: 'FOUND', address }
}

export const noneNearbyResponse: NearestAddressResponse = { result: 'NONE_NEARBY' }
