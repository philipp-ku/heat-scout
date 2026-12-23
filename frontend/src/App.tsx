import { useState } from 'react'
import type { FoundAddress } from './api/types.ts'
import './App.css'
import { type BaseYear, DEFAULT_BASE_YEAR } from './map/baseYears.ts'
import { MapPanel } from './map/MapPanel.tsx'
import { MapView } from './map/MapView.tsx'
import { ResultPanel } from './result/ResultPanel.tsx'
import { AddressSearch } from './search/AddressSearch.tsx'

export default function App() {
  const [selectedAddress, setSelectedAddress] = useState<FoundAddress>()
  const [baseYear, setBaseYear] = useState<BaseYear>(DEFAULT_BASE_YEAR)

  return (
    <div className="app">
      <MapView location={selectedAddress?.location} baseYear={baseYear} />
      <div className="app-card">
        <AddressSearch onSelect={setSelectedAddress} onEdit={() => setSelectedAddress(undefined)} />
        {selectedAddress && <ResultPanel location={selectedAddress.location} />}
      </div>
      <MapPanel baseYear={baseYear} onBaseYearChange={setBaseYear} />
    </div>
  )
}
