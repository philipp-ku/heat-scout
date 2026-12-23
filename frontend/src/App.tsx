import { useState } from 'react'
import type { FoundAddress } from './api/types.ts'
import './App.css'
import { MapView } from './map/MapView.tsx'
import { ResultPanel } from './result/ResultPanel.tsx'
import { AddressSearch } from './search/AddressSearch.tsx'

export default function App() {
  // The selected address is also read by the map marker (#77).
  const [selectedAddress, setSelectedAddress] = useState<FoundAddress>()

  return (
    <>
      <MapView />
      <div className="app-card">
        <AddressSearch onSelect={setSelectedAddress} onEdit={() => setSelectedAddress(undefined)} />
        {selectedAddress && <ResultPanel location={selectedAddress.location} />}
      </div>
    </>
  )
}
