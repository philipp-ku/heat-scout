import type { ReactNode } from 'react'

interface ExternalLinkProps {
  readonly url: string
  readonly children: ReactNode
}

/** A link to a page outside the app; it opens in a new tab. */
export function ExternalLink({ url, children }: ExternalLinkProps) {
  return (
    <a href={url} target="_blank" rel="noopener noreferrer">
      {children}
    </a>
  )
}
