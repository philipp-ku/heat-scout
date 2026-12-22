import { useState } from 'react'
import type { FoundAddress } from './api/types.ts'
import { MapView } from './map/MapView.tsx'
import { AddressSearch } from './search/AddressSearch.tsx'

export default function App() {
  // The selected address is read by the result panel (#74) and the map marker (#77).
  const [, setSelectedAddress] = useState<FoundAddress>()

  return (
    <>
      <MapView />
      <AddressSearch onSelect={setSelectedAddress} />
    </>
  )
}
