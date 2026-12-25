import type { HeatPumpHint as Hint } from '../api/types.ts'
import type { HeatNetworkOption } from './heatNetworkOption.ts'

interface HeatPumpHintProps {
  readonly hint: Hint
  readonly heatNetwork: HeatNetworkOption | undefined
}

// STUB for the tests of #109, to be replaced by the implementation.
export function HeatPumpHint(_props: HeatPumpHintProps) {
  return null
}
