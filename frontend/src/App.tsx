import { useState } from 'react'
import type { FoundAddress } from './api/types.ts'
import './App.css'
import { type BaseYear, type City, DEFAULT_CITY, HEAT_PLANS, yearInPlan } from './map/heatPlans.ts'
import { MapPanel } from './map/MapPanel.tsx'
import type { MapTarget } from './map/mapTarget.ts'
import { MapView } from './map/MapView.tsx'
import { ResultPanel } from './result/ResultPanel.tsx'
import { AddressSearch } from './search/AddressSearch.tsx'

export default function App() {
  const [selectedAddress, setSelectedAddress] = useState<FoundAddress>()
  const [city, setCity] = useState<City>(DEFAULT_CITY)
  const [baseYear, setBaseYear] = useState<BaseYear>(HEAT_PLANS[DEFAULT_CITY].defaultYear)
  const [mapTarget, setMapTarget] = useState<MapTarget>({ kind: 'plan', city: DEFAULT_CITY })

  const showsBothCities = selectedAddress !== undefined && selectedAddress.city !== city

  function selectPlan(nextCity: City, target: MapTarget): void {
    setCity(nextCity)
    setBaseYear(yearInPlan(nextCity, baseYear))
    setMapTarget(target)
  }

  function selectAddress(address: FoundAddress, kind: 'address' | 'clickedAddress'): void {
    setSelectedAddress(address)
    selectPlan(address.city, { kind, location: address.location })
  }

  return (
    <div className={showsBothCities ? 'app app--both-cities' : 'app'}>
      <MapView
        city={city}
        baseYear={baseYear}
        target={mapTarget}
        location={selectedAddress?.location}
        addressCity={selectedAddress?.city}
        onAddressSelect={(address) => selectAddress(address, 'clickedAddress')}
      />
      <div className="app-card">
        <AddressSearch
          address={selectedAddress}
          onSelect={(address) => selectAddress(address, 'address')}
          onEdit={() => setSelectedAddress(undefined)}
        />
        {selectedAddress && <ResultPanel address={selectedAddress} />}
      </div>
      <MapPanel
        city={city}
        onCityChange={(nextCity) => selectPlan(nextCity, { kind: 'plan', city: nextCity })}
        baseYear={baseYear}
        onBaseYearChange={setBaseYear}
      />
    </div>
  )
}
