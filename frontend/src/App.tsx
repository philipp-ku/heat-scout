import { useState } from 'react'
import type { FoundAddress } from './api/types.ts'
import './App.css'
import { DEFAULT_BASE_YEAR } from './map/baseYears.ts'
import { MapView } from './map/MapView.tsx'
import { ResultPanel } from './result/ResultPanel.tsx'
import { AddressSearch } from './search/AddressSearch.tsx'

export default function App() {
  // The selected address is also read by the map marker (#77).
  const [selectedAddress, setSelectedAddress] = useState<FoundAddress>()

  return (
    <>
      {/* STUB (#77, test-writer): fixed year, only so that the required prop is set. */}
      <MapView baseYear={DEFAULT_BASE_YEAR} />
      <div className="app-card">
        <AddressSearch onSelect={setSelectedAddress} onEdit={() => setSelectedAddress(undefined)} />
        {selectedAddress && <ResultPanel location={selectedAddress.location} />}
      </div>
    </>
  )
}
