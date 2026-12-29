import type { ReactNode } from 'react'

export type SectionIconName = 'heatSupply' | 'heatingToday' | 'heatPump' | 'geothermal' | 'solar'

const SHAPES: Readonly<Record<SectionIconName, ReactNode>> = {
  // A house on the pipe of a heat network.
  heatSupply: (
    <>
      <path d="M5.5 15V8.5L12 3l6.5 5.5V15z" />
      <path d="M12 15v6M2 21h20" />
    </>
  ),
  // A radiator.
  heatingToday: (
    <>
      <rect x="2.5" y="4.5" width="19" height="13" rx="2" />
      <path d="M7.25 8v6M12 8v6M16.75 8v6M6 17.5V21M18 17.5V21" />
    </>
  ),
  // The outdoor unit of a heat pump.
  heatPump: (
    <>
      <rect x="2" y="3.5" width="20" height="15" rx="2" />
      <circle cx="9.5" cy="11" r="4.5" />
      <path d="M9.5 11V6.5M9.5 11l3.9 2.25M9.5 11l-3.9 2.25M18 8.5v5M6 18.5V21M18 18.5V21" />
    </>
  ),
  // A probe in the ground.
  geothermal: (
    <>
      <path d="M2 7.5h20" />
      <path d="M9 3v15a3 3 0 0 0 6 0V3" />
      <path d="M2.5 12.5h3M18.5 12.5h3M2.5 17.5h3M18.5 17.5h3" />
    </>
  ),
  // The sun above a solar panel.
  solar: (
    <>
      <circle cx="6.5" cy="6.5" r="2.25" />
      <path d="M6.5 1.5v.3M1.5 6.5h.3M3 3l.2.2M10 3l-.2.2M3 10l.2-.2" />
      <path d="M11 11h8l3 10H8z" />
      <path d="M9.5 16h11M15 11v10" />
    </>
  ),
}

interface SectionIconProps {
  readonly name: SectionIconName
}

/** The symbol of a result section. Screen readers skip it, because the title next to it names the topic. */
export function SectionIcon({ name }: SectionIconProps) {
  return (
    <svg className="section-icon" data-icon={name} viewBox="0 0 24 24" aria-hidden="true">
      {SHAPES[name]}
    </svg>
  )
}
