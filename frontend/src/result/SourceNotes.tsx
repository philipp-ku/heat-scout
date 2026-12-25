import type { FactSource } from '../api/types.ts'
import { SourceNote } from './SourceNote.tsx'

interface SourceNotesProps {
  readonly sources: readonly FactSource[]
}

/** The sources of the shown values; values with the same source and data date share one note. */
export function SourceNotes({ sources }: SourceNotesProps) {
  const distinctSources = new Map(sources.map((source) => [sourceKey(source), source]))
  return [...distinctSources].map(([key, source]) => <SourceNote key={key} source={source} />)
}

function sourceKey({ sourceId, dataDate }: FactSource): string {
  return `${sourceId} ${dataDate}`
}
