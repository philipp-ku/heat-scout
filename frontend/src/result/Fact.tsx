import type { ReactNode } from 'react'

interface FactProps {
  readonly title: string
  readonly children: ReactNode
}

/** One fact of a result section: its heading and its value as text. */
export function Fact({ title, children }: FactProps) {
  return (
    <>
      <h3 className="fact__title">{title}</h3>
      <p className="fact__value">{children}</p>
    </>
  )
}
