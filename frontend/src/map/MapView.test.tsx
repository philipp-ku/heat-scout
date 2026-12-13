import { render, screen } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { fakeMaps, resetFakeMaps } from '../test/fakeMaplibre.ts'
import { MapView } from './MapView.tsx'

vi.mock('maplibre-gl', () => import('../test/fakeMaplibre.ts'))

describe('MapView', () => {
  beforeEach(() => {
    resetFakeMaps()
  })

  it('given no map, when it mounts, then it creates exactly one MapLibre map in its container element', () => {
    render(<MapView />)

    expect(fakeMaps).toHaveLength(1)
    expect(fakeMaps[0].options.container).toBe(screen.getByTestId('map'))
    expect(fakeMaps[0].remove).not.toHaveBeenCalled()
  })

  it('given a mounted map, when it unmounts, then it removes the map exactly once', () => {
    const { unmount } = render(<MapView />)

    unmount()

    expect(fakeMaps).toHaveLength(1)
    expect(fakeMaps[0].remove).toHaveBeenCalledTimes(1)
  })

  it('given an unmounted map, when it mounts again, then it creates a new map and leaves the old one removed', () => {
    render(<MapView />).unmount()

    render(<MapView />)

    expect(fakeMaps).toHaveLength(2)
    const [first, second] = fakeMaps
    expect(second).not.toBe(first)
    expect(first.remove).toHaveBeenCalledTimes(1)
    expect(second.remove).not.toHaveBeenCalled()
    expect(second.options.container).toBe(screen.getByTestId('map'))
  })
})
