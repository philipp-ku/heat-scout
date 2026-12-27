import type { ReactNode } from 'react'

interface ExternalLinkProps {
  readonly url: string
  readonly children: ReactNode
}

/** A link that opens in a new tab, so that the selected address stays. */
export function ExternalLink({ url, children }: ExternalLinkProps) {
  return (
    <a href={url} target="_blank" rel="noopener noreferrer">
      {children}
    </a>
  )
}
