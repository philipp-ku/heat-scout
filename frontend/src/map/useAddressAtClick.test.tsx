// Clicks on the map (US-206), tested through MapView with a fake map and a fake API function.
import { act, fireEvent, render, screen } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { findNearestAddress } from '../api/findNearestAddress.ts'
import type { PostOutcome } from '../api/postJson.ts'
import type { FoundAddress, GeoJsonPoint, NearestAddressResponse } from '../api/types.ts'
import { i18n } from '../i18n/i18n.ts'
import { foundNearby, jungfernstieg1, noneNearbyResponse, torstrasse1, torstrasse11 } from '../test/addressFixtures.ts'
import { type Deferred, deferred } from '../test/deferred.ts'
import { type FakeMap, fakeMaps, type FakePoint, resetFakeMaps } from '../test/fakeMaplibre.ts'
import { advanceTime, flushPromises } from '../test/timers.ts'
import { HEAT_SUPPLY_SOURCE_ID } from './heatSupplyLayers.ts'
import { freeMapPadding } from './mapPadding.ts'
import { type MapTarget, targetCamera } from './mapTarget.ts'
import { MapView } from './MapView.tsx'

vi.mock('maplibre-gl', () => import('../test/fakeMaplibre.ts'))
vi.mock('../api/findNearestAddress.ts', () => ({ findNearestAddress: vi.fn() }))

const findNearestAddressMock = vi.mocked(findNearestAddress)

/** How long a click waits for the second click of a double click (design of #124). */
const DOUBLE_CLICK_MS = 300

const DESKTOP = { width: 1280, height: 800 }
const PHONE = { width: 375, height: 700 }
/** Two points of the desktop page that no card covers. */
const POINT: FakePoint = { x: 700, y: 250 }
const OTHER_POINT: FakePoint = { x: 850, y: 300 }

const NO_ADDRESS = 'There is no address near this place. MyHeatPlan covers only Berlin and Hamburg so far.'
const FAILED = 'The address could not be determined. Please try again later.'
const TILES_FAILED = 'The areas of the heat plan could not be loaded. Please move the map or try again later.'

type NearestOutcome = PostOutcome<NearestAddressResponse>

/** The start view is at street level. */
const STREET_VIEW = {
  city: 'BERLIN',
  baseYear: 2040,
  target: { kind: 'address', location: torstrasse1.location } as MapTarget,
} as const

let onAddressSelect: ReturnType<typeof vi.fn<(address: FoundAddress) => void>>

type Props = Partial<Parameters<typeof MapView>[0]>

function stubPageSize({ width, height }: typeof DESKTOP): void {
  vi.stubGlobal('innerWidth', width)
  vi.stubGlobal('innerHeight', height)
}

function renderLoadedMap(props: Props = {}) {
  const view = (changed: Props = {}) => (
    <MapView {...STREET_VIEW} onAddressSelect={onAddressSelect} {...props} {...changed} />
  )
  const { rerender, unmount } = render(view())
  const [map] = fakeMaps
  act(() => map.finishLoading())
  return { map, unmount, change: (changed: Props) => rerender(view(changed)) }
}

function answerWith(outcome: NearestOutcome): void {
  findNearestAddressMock.mockResolvedValue(outcome)
}

/** Lets each request wait for its own answer, in the order of the requests. */
function answerLater(count: number): Deferred<NearestOutcome>[] {
  const answers = Array.from({ length: count }, () => deferred<NearestOutcome>())
  for (const { promise } of answers) {
    findNearestAddressMock.mockReturnValueOnce(promise)
  }
  return answers
}

function found(address: FoundAddress): NearestOutcome {
  return { kind: 'answer', response: foundNearby(address) }
}

async function clickAndWait(map: FakeMap, point: FakePoint = POINT): Promise<void> {
  act(() => map.click(point))
  await advanceTime(DOUBLE_CLICK_MS)
}

function placeAt(map: FakeMap, point: FakePoint): GeoJsonPoint {
  return { type: 'Point', coordinates: map.unproject(point).toArray() }
}

function requestedPlaces(): GeoJsonPoint[] {
  return findNearestAddressMock.mock.calls.map(([place]) => place)
}

/** Whether a request was aborted; undefined if it was never sent. */
function isAborted(request: number): boolean | undefined {
  return findNearestAddressMock.mock.calls[request]?.[1].aborted
}

/** Shows that the map reacts to clicks at all, after a test in which nothing may happen. */
async function expectNextClickSelects(map: FakeMap): Promise<void> {
  act(() => map.goTo([13.41, 52.53], 15))
  await clickAndWait(map)
  expect(findNearestAddressMock).toHaveBeenCalledTimes(1)
  expect(onAddressSelect).toHaveBeenCalledTimes(1)
}

beforeEach(() => {
  resetFakeMaps()
  vi.useFakeTimers()
  stubPageSize(DESKTOP)
  onAddressSelect = vi.fn<(address: FoundAddress) => void>()
  findNearestAddressMock.mockReset()
  answerWith(found(torstrasse11))
})

afterEach(async () => {
  vi.useRealTimers()
  vi.unstubAllGlobals()
  await act(async () => {
    await i18n.changeLanguage('en')
  })
})

describe('AC1: a click at street level', () => {
  it('given an address near the place, when the user clicks, then the address nearest to the clicked place is selected and the map stays', async () => {
    const { map } = renderLoadedMap()
    const place = placeAt(map, POINT)

    await clickAndWait(map)

    expect(requestedPlaces()).toEqual([place])
    expect(onAddressSelect).toHaveBeenCalledTimes(1)
    expect(onAddressSelect).toHaveBeenCalledWith(torstrasse11)
    expect(map.cameraMoves).toEqual([])
    expect(screen.queryByRole('status')).not.toBeInTheDocument()
  })

  // A flight to zoom level 15 may end slightly below it.
  it.each([14.9999999, 15, 17.3])('given zoom level %d, when the user clicks, then an address is selected', async (zoom) => {
    const { map } = renderLoadedMap()
    act(() => map.goTo([13.41, 52.53], zoom))

    await clickAndWait(map)

    expect(onAddressSelect).toHaveBeenCalledTimes(1)
    expect(map.cameraMoves).toEqual([])
  })

  it('given a click, when a double click is still possible, then nothing is requested yet', async () => {
    const { map } = renderLoadedMap()

    act(() => map.click(POINT))
    await advanceTime(DOUBLE_CLICK_MS - 1)
    expect(findNearestAddressMock).not.toHaveBeenCalled()

    await advanceTime(1)
    expect(findNearestAddressMock).toHaveBeenCalledTimes(1)
  })

  it('given a map that is still loading, when the user clicks, then only clicks after loading select an address', async () => {
    render(<MapView {...STREET_VIEW} onAddressSelect={onAddressSelect} />)
    const [map] = fakeMaps

    await clickAndWait(map)
    act(() => map.finishLoading())
    await advanceTime(DOUBLE_CLICK_MS)
    expect(findNearestAddressMock).not.toHaveBeenCalled()

    await clickAndWait(map)
    expect(onAddressSelect).toHaveBeenCalledTimes(1)
  })

  it('given a pending request, when the year and the callback change, then the address is still selected with the current callback', async () => {
    const [answer] = answerLater(1)
    const { map, change } = renderLoadedMap()
    await clickAndWait(map)
    const newCallback = vi.fn<(address: FoundAddress) => void>()

    change({ baseYear: 2030, onAddressSelect: newCallback })
    answer.resolve(found(torstrasse11))
    await flushPromises()

    expect(isAborted(0)).toBe(false)
    expect(newCallback).toHaveBeenCalledTimes(1)
    expect(newCallback).toHaveBeenCalledWith(torstrasse11)
    expect(onAddressSelect).not.toHaveBeenCalled()
  })

  it('given the zoom level, when it crosses street level, then only street level shows that places can be selected', () => {
    const { map } = renderLoadedMap()
    const container = screen.getByTestId('map')
    expect(container).toHaveClass('map-view', 'map-view--selectable')

    act(() => map.zoomTo(14.9))
    expect(container).not.toHaveClass('map-view--selectable')

    act(() => map.zoomTo(15))
    expect(container).toHaveClass('map-view', 'map-view--selectable')
    // The class that MapLibre needs for its own styles.
    expect(container).toHaveClass('maplibregl-map')
  })
})

describe('AC4: a click below street level', () => {
  it.each([
    { zoom: 14.9, viewport: DESKTOP, location: undefined },
    { zoom: 12, viewport: DESKTOP, location: torstrasse1.location },
    { zoom: 9, viewport: PHONE, location: undefined },
    { zoom: 9, viewport: PHONE, location: torstrasse1.location },
  ])('given zoom level $zoom on $viewport.width px and the selected location $location, when the user clicks, then the map moves to the place at street level and selects nothing', async ({ zoom, viewport, location }) => {
    stubPageSize(viewport)
    const { map } = renderLoadedMap({ location })
    act(() => map.goTo([13.41, 52.53], zoom))
    const point = { x: 187, y: 400 }
    const { coordinates } = placeAt(map, point)

    await clickAndWait(map, point)

    expect(map.cameraMoves.map(({ method }) => method)).toEqual(['easeTo'])
    expect(map.camera).toEqual({
      center: coordinates,
      zoom: 15,
      padding: freeMapPadding(viewport, location !== undefined),
    })
    // MapLibre skips the animation for users who prefer reduced motion, unless it is essential.
    expect(map.cameraMoves[0].options.essential).not.toBe(true)
    expect(findNearestAddressMock).not.toHaveBeenCalled()
    expect(onAddressSelect).not.toHaveBeenCalled()
  })

  it('given a click that zoomed in, when the user clicks again, then an address is selected', async () => {
    const { map } = renderLoadedMap()
    act(() => map.goTo([13.41, 52.53], 11))
    await clickAndWait(map)

    await clickAndWait(map)

    expect(onAddressSelect).toHaveBeenCalledTimes(1)
    expect(map.cameraMoves).toHaveLength(1)
  })
})

describe('AC5: no address', () => {
  it('given no address near the place, when the user clicks, then a message says so and nothing is selected', async () => {
    answerWith({ kind: 'answer', response: noneNearbyResponse })
    const { map } = renderLoadedMap()

    await clickAndWait(map)

    expect(screen.getByRole('status')).toHaveTextContent(NO_ADDRESS)
    expect(onAddressSelect).not.toHaveBeenCalled()
  })

  it.each(['failed', 'invalid'] as const)('given the outcome "%s", when the user clicks, then a message says that the address could not be determined', async (kind) => {
    answerWith({ kind })
    const { map } = renderLoadedMap()

    await clickAndWait(map)

    expect(screen.getByRole('status')).toHaveTextContent(FAILED)
    expect(onAddressSelect).not.toHaveBeenCalled()
  })

  it('given a request that rejects, when the user clicks, then a message says that the address could not be determined', async () => {
    findNearestAddressMock.mockRejectedValue(new Error('unexpected'))
    const { map } = renderLoadedMap()

    await clickAndWait(map)

    expect(screen.getByRole('status')).toHaveTextContent(FAILED)
  })

  it('given German as language, when there is no address or the request fails, then both messages are German', async () => {
    await act(async () => {
      await i18n.changeLanguage('de')
    })
    const { map } = renderLoadedMap()

    answerWith({ kind: 'answer', response: noneNearbyResponse })
    await clickAndWait(map)
    expect(screen.getByRole('status')).toHaveTextContent(
      'In der Nähe dieses Ortes gibt es keine Adresse. MyHeatPlan deckt bisher nur Berlin und Hamburg ab.',
    )

    answerWith({ kind: 'failed' })
    await clickAndWait(map)
    expect(screen.getByRole('status')).toHaveTextContent(
      'Die Adresse konnte nicht ermittelt werden. Bitte später noch einmal versuchen.',
    )
  })

  describe('and its message', () => {
    async function renderWithMessage() {
      answerWith({ kind: 'answer', response: noneNearbyResponse })
      const view = renderLoadedMap()
      await clickAndWait(view.map)
      expect(screen.getByText(NO_ADDRESS)).toBeInTheDocument()
      return view
    }

    it('given the message, when the user clicks again, then it disappears at once', async () => {
      const { map } = await renderWithMessage()

      act(() => map.click(OTHER_POINT))

      expect(screen.queryByText(NO_ADDRESS)).not.toBeInTheDocument()
    })

    it('given the message, when the user moves the map, then it disappears', async () => {
      const { map } = await renderWithMessage()

      act(() => map.drag(POINT, OTHER_POINT))

      expect(screen.queryByText(NO_ADDRESS)).not.toBeInTheDocument()
    })

    it.each([
      { change: 'another address is selected', props: { location: torstrasse11.location } },
      { change: 'the map gets a new target', props: { target: { kind: 'plan', city: 'BERLIN' } } },
    ] as const)('given the message, when $change, then it disappears', async ({ props }) => {
      const { change } = await renderWithMessage()

      change(props)

      expect(screen.queryByText(NO_ADDRESS)).not.toBeInTheDocument()
    })

    it('given the message, when only the year changes, then it stays', async () => {
      const { change } = await renderWithMessage()

      change({ baseYear: 2030 })

      expect(screen.getByText(NO_ADDRESS)).toBeInTheDocument()
    })

    it('given the message, when the heat supply areas cannot be loaded, then only this more important message is shown', async () => {
      const { map } = await renderWithMessage()

      act(() => map.fire('error', { sourceId: HEAT_SUPPLY_SOURCE_ID, error: new Error('Failed to fetch') }))

      expect(screen.getByRole('alert')).toHaveTextContent(TILES_FAILED)
      expect(screen.queryByText(NO_ADDRESS)).not.toBeInTheDocument()
    })
  })
})

describe('AC6: other gestures', () => {
  async function expectNothingSelected(map: FakeMap): Promise<void> {
    await advanceTime(2 * DOUBLE_CLICK_MS)
    expect(findNearestAddressMock).not.toHaveBeenCalled()
    expect(onAddressSelect).not.toHaveBeenCalled()
    expect(map.cameraMoves).toEqual([])
  }

  it.each([
    { gesture: 'double click', zoom: 15 },
    { gesture: 'double click', zoom: 12 },
    // The browser sends no second click for a double tap, because MapLibre prevents it.
    { gesture: 'double tap', zoom: 15 },
    { gesture: 'double tap', zoom: 12 },
  ])('given zoom level $zoom, when the user zooms with a $gesture, then the map only zooms in by one level', async ({ gesture, zoom }) => {
    const { map } = renderLoadedMap()
    act(() => map.goTo([13.41, 52.53], zoom))

    act(() => (gesture === 'double click' ? map.doubleClick(POINT) : map.doubleTap(POINT)))

    await expectNothingSelected(map)
    expect(map.getZoom()).toBe(zoom + 1)
    await expectNextClickSelects(map)
  })

  it('given a first click, when the second click of a double click follows shortly before the end of the waiting time, then nothing is selected', async () => {
    const { map } = renderLoadedMap()

    act(() => map.click(POINT))
    await advanceTime(DOUBLE_CLICK_MS - 1)
    act(() => map.finishDoubleClick(POINT))

    await expectNothingSelected(map)
    await expectNextClickSelects(map)
  })

  it('given a slow double click, when the request of the first click is already pending, then it is aborted and nothing is selected', async () => {
    const [answer] = answerLater(1)
    const { map } = renderLoadedMap()
    await clickAndWait(map)
    expect(findNearestAddressMock).toHaveBeenCalledTimes(1)

    act(() => map.finishDoubleClick(POINT))
    expect(isAborted(0)).toBe(true)
    answer.resolve(found(torstrasse11))
    await advanceTime(DOUBLE_CLICK_MS)

    expect(findNearestAddressMock).toHaveBeenCalledTimes(1)
    expect(onAddressSelect).not.toHaveBeenCalled()
  })

  // MapLibre accepts up to 500 ms between two taps and reports no second click for them.
  it('given a slow double tap, when the map starts to zoom while the request is pending, then it is aborted and nothing is selected', async () => {
    const [answer] = answerLater(1)
    const { map } = renderLoadedMap()
    await clickAndWait(map)
    expect(findNearestAddressMock).toHaveBeenCalledTimes(1)

    act(() => map.zoomTo(16))
    expect(isAborted(0)).toBe(true)
    answer.resolve(found(torstrasse11))
    await flushPromises()

    expect(onAddressSelect).not.toHaveBeenCalled()
  })

  it('given two clicks in quick succession, when no double click is reported, then nothing is selected either', async () => {
    const { map } = renderLoadedMap()

    act(() => map.click(POINT))
    await advanceTime(DOUBLE_CLICK_MS / 2)
    act(() => map.click(OTHER_POINT))

    await expectNothingSelected(map)
    await expectNextClickSelects(map)
  })

  it('given the map, when the user drags and zooms it, then nothing is selected', async () => {
    const { map } = renderLoadedMap()

    act(() => map.drag(POINT, OTHER_POINT))
    act(() => map.goTo([13.42, 52.52], 16))

    await expectNothingSelected(map)
    await expectNextClickSelects(map)
  })

  // The pin stands above its location, so the place below the pointer is a different one.
  it.each([15, 12])('given a marked address at zoom level %d, when the user clicks on its marker, then nothing happens', async (zoom) => {
    const { map } = renderLoadedMap({ location: torstrasse1.location })
    act(() => map.goTo([13.41, 52.53], zoom))

    fireEvent.click(map.markers[0].getElement(), { clientX: POINT.x, clientY: POINT.y })

    await expectNothingSelected(map)
    await expectNextClickSelects(map)
  })
})

describe('requests that are out of date', () => {
  it('given a pending request, when the user clicks another place, then it is aborted and only the new place counts, whatever answer comes first', async () => {
    const [first, second] = answerLater(2)
    const { map } = renderLoadedMap()
    const places = [placeAt(map, POINT), placeAt(map, OTHER_POINT)]
    await clickAndWait(map, POINT)

    act(() => map.click(OTHER_POINT))
    expect(isAborted(0)).toBe(true)
    await advanceTime(DOUBLE_CLICK_MS)
    second.resolve(found(torstrasse11))
    await flushPromises()
    first.resolve(found(torstrasse1))
    await flushPromises()

    expect(requestedPlaces()).toEqual(places)
    expect(isAborted(1)).toBe(false)
    expect(onAddressSelect.mock.calls).toEqual([[torstrasse11]])
  })

  it('given an aborted request, when it rejects, then no message is shown', async () => {
    const [first] = answerLater(2)
    const { map } = renderLoadedMap()
    await clickAndWait(map)

    await clickAndWait(map, OTHER_POINT)
    expect(isAborted(0)).toBe(true)
    first.reject(new DOMException('The operation was aborted.', 'AbortError'))
    await flushPromises()

    expect(screen.queryByRole('status')).not.toBeInTheDocument()
  })

  const CHANGES = [
    { change: 'the map gets a new target', props: { target: { kind: 'plan', city: 'HAMBURG' } } },
    { change: 'another address is selected', props: { location: jungfernstieg1.location } },
    { change: 'the selected address is removed', props: { location: undefined } },
  ] as const

  it.each(CHANGES)('given a pending request, when $change, then it is aborted and its late answer does not count', async ({ props }) => {
    const [answer] = answerLater(1)
    const { map, change } = renderLoadedMap({ location: torstrasse1.location })
    await clickAndWait(map)
    expect(isAborted(0)).toBe(false)

    change(props)
    expect(isAborted(0)).toBe(true)
    answer.resolve(found(torstrasse11))
    await flushPromises()

    expect(onAddressSelect).not.toHaveBeenCalled()
  })

  it.each(CHANGES)('given a click that waits for a double click, when $change, then nothing is requested', async ({ props }) => {
    const { map, change } = renderLoadedMap({ location: torstrasse1.location })
    act(() => map.click(POINT))

    change(props)
    await advanceTime(DOUBLE_CLICK_MS)

    expect(findNearestAddressMock).not.toHaveBeenCalled()
    await expectNextClickSelects(map)
  })

  it('given a pending request, when the map unmounts, then it is aborted and its late answer does not count', async () => {
    const [answer] = answerLater(1)
    const { map, unmount } = renderLoadedMap()
    await clickAndWait(map)

    unmount()
    expect(isAborted(0)).toBe(true)
    answer.resolve(found(torstrasse11))
    await flushPromises()

    expect(onAddressSelect).not.toHaveBeenCalled()
  })

  it('given a click that waits for a double click, when the map unmounts, then nothing is requested', async () => {
    const { map, unmount } = renderLoadedMap()
    await clickAndWait(map)
    expect(findNearestAddressMock).toHaveBeenCalledTimes(1)
    findNearestAddressMock.mockClear()
    act(() => map.click(POINT))

    unmount()
    await advanceTime(DOUBLE_CLICK_MS)

    expect(findNearestAddressMock).not.toHaveBeenCalled()
  })
})

describe('AC3: the map after an address was selected by click', () => {
  /** Selects the address at a point like the app does after a click. */
  function selectAt(point: FakePoint, viewport: typeof DESKTOP, zoom: number) {
    stubPageSize(viewport)
    const { map, change } = renderLoadedMap()
    act(() => map.goTo([13.41, 52.53], zoom))
    const before = map.camera
    const location = placeAt(map, point)
    change({ location, target: { kind: 'clickedAddress', location } })
    return { map, before, location }
  }

  it.each([
    { viewport: DESKTOP, point: { x: 700, y: 250 }, zoom: 17 },
    { viewport: DESKTOP, point: { x: 1200, y: 300 }, zoom: 15 },
    { viewport: PHONE, point: { x: 187, y: 400 }, zoom: 16.5 },
  ])('given $viewport.width px and a marker at $point.x, $point.y that no card covers, when it is shown, then the map does not move', ({ viewport, point, zoom }) => {
    const { map, before, location } = selectAt(point, viewport, zoom)

    expect(map.markers.map((marker) => marker.coordinates)).toEqual([location.coordinates])
    expect(map.cameraMoves).toEqual([])
    expect(map.camera).toEqual(before)
  })

  it.each([
    { viewport: DESKTOP, point: { x: 200, y: 300 }, zoom: 17 },
    { viewport: DESKTOP, point: { x: 1100, y: 600 }, zoom: 15 },
    { viewport: PHONE, point: { x: 187, y: 200 }, zoom: 16.5 },
  ])('given $viewport.width px and a marker at $point.x, $point.y that a card would cover, when it is shown, then the map moves it to the free part and keeps its zoom level', ({ viewport, point, zoom }) => {
    const { map, location } = selectAt(point, viewport, zoom)

    expect(map.cameraMoves.map(({ method }) => method)).toEqual(['easeTo'])
    expect(map.cameraMoves[0].options.essential).not.toBe(true)
    expect(map.camera).toEqual({ center: location.coordinates, zoom, padding: freeMapPadding(viewport, true) })
  })

  it('given an address selected by click, when the language changes, then the new map starts at the address at street level', async () => {
    const { location } = selectAt(POINT, DESKTOP, 17)

    await act(async () => {
      await i18n.changeLanguage('de')
    })

    expect(fakeMaps).toHaveLength(2)
    expect(fakeMaps[1].camera).toEqual(targetCamera({ kind: 'address', location }, DESKTOP, true))
    act(() => fakeMaps[1].finishLoading())
    expect(fakeMaps[1].cameraMoves).toEqual([])
  })
})
