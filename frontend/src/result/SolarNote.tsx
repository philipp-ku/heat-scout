import { useId, useState } from 'react'
import { useTranslation } from 'react-i18next'
import type { SolarPotential } from '../api/types.ts'

interface SolarNoteProps {
  readonly note: NonNullable<SolarPotential['note']>
}

/** A note about the solar potential that opens and closes with its link; nothing for a code of a newer backend. */
export function SolarNote({ note }: SolarNoteProps) {
  const { t, i18n } = useTranslation()
  const [open, setOpen] = useState(false)
  const textId = useId()
  if (!i18n.exists(`solar.note.${note}`)) {
    return null
  }

  return (
    <>
      <button
        type="button"
        className="note-link"
        aria-expanded={open}
        aria-controls={textId}
        onClick={() => setOpen(!open)}
      >
        {t('solar.noteLink')}
      </button>
      <p id={textId} className="result-panel__text" hidden={!open}>
        {t(`solar.note.${note}`)}
      </p>
    </>
  )
}
