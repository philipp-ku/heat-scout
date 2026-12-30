import { useState } from 'react'
import type { FoundAddress } from './api/types.ts'
import './App.css'
import { Brand } from './brand/Brand.tsx'
import { Disclaimer } from './Disclaimer.tsx'
import { Introduction } from './Introduction.tsx'
import { type BaseYear, type City, DEFAULT_CITY, HEAT_PLANS, yearInPlan } from './map/heatPlans.ts'
import { MapPanel } from './map/MapPanel.tsx'
import type { MapTarget } from './map/mapTarget.ts'
import { MapView } from './map/MapView.tsx'
import { ResultPanel } from './result/ResultPanel.tsx'
import type { ResultTopic } from './result/resultTopics.ts'
import { AddressSearch } from './search/AddressSearch.tsx'

export default function App() {
  const [selectedAddress, setSelectedAddress] = useState<FoundAddress>()
  // Kept here, because the result is removed while the user searches for another address.
  const [topic, setTopic] = useState<ResultTopic>('heat')
  const [city, setCity] = useState<City>(DEFAULT_CITY)
  const [baseYear, setBaseYear] = useState<BaseYear>(HEAT_PLANS[DEFAULT_CITY].defaultYear)
  const [mapTarget, setMapTarget] = useState<MapTarget>({ kind: 'plan', city: DEFAULT_CITY })

  function selectPlan(nextCity: City, target: MapTarget): void {
    setCity(nextCity)
    setBaseYear(yearInPlan(nextCity, baseYear))
    setMapTarget(target)
  }

  function selectAddress(address: FoundAddress, kind: 'address' | 'clickedAddress'): void {
    setSelectedAddress(address)
    selectPlan(address.city, { kind, location: address.location })
  }

  function selectPlanWithoutAddress(nextCity: City): void {
    setSelectedAddress(undefined)
    selectPlan(nextCity, { kind: 'plan', city: nextCity })
  }

  return (
    <div className="app">
      <MapView
        city={city}
        baseYear={baseYear}
        target={mapTarget}
        location={selectedAddress?.location}
        onAddressSelect={(address) => selectAddress(address, 'clickedAddress')}
      />
      <div className="app-card">
        <Brand />
        <AddressSearch
          address={selectedAddress}
          onSelect={(address) => selectAddress(address, 'address')}
          onEdit={() => setSelectedAddress(undefined)}
        />
        {selectedAddress ? (
          <ResultPanel address={selectedAddress} topic={topic} onTopicChange={setTopic} />
        ) : (
          <Introduction />
        )}
        <Disclaimer />
      </div>
      <MapPanel
        city={city}
        onCityChange={selectPlanWithoutAddress}
        baseYear={baseYear}
        onBaseYearChange={setBaseYear}
      />
    </div>
  )
}
