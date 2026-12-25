import { type ChangeEvent, type FormEvent, type KeyboardEvent, useId, useState } from 'react'
import { useTranslation } from 'react-i18next'
import type { AddressSearchResponse, FoundAddress } from '../api/types.ts'
import type { en } from '../i18n/locales/en.ts'
import './AddressSearch.css'
import { type AddressSuggestions, useAddressSuggestions } from './useAddressSuggestions.ts'

type MessageKey = `search.${Exclude<keyof typeof en.search, 'label'>}`

// One entry per result kind of the API contract, so a new kind fails the type check.
const ANSWER_MESSAGES: Readonly<Record<AddressSearchResponse['result'], MessageKey | undefined>> = {
  MATCH: undefined,
  CANDIDATES: undefined,
  NOT_FOUND: 'search.notFound',
  OUTSIDE_COVERAGE: 'search.outsideCoverage',
}

const NO_HIGHLIGHT = -1

// The API rejects longer input (ADR-0013 contract of the address search).
const MAX_QUERY_LENGTH = 100

const ARROW_STEPS: Readonly<Partial<Record<string, 1 | -1>>> = { ArrowDown: 1, ArrowUp: -1 }

interface AddressSearchProps {
  readonly onSelect: (address: FoundAddress) => void
  /** Called once when the user changes the text after selecting an address. */
  readonly onEdit?: () => void
  /**
   * The selected address; another object replaces the text, e.g. after a click on the map.
   * Removing it from outside empties the field; after an edit by the user the text stays.
   */
  readonly address?: FoundAddress
}

/** Address search as a WAI-ARIA 1.2 combobox with a list of suggested addresses. */
export function AddressSearch({ onSelect, onEdit, address }: AddressSearchProps) {
  const { t } = useTranslation()
  const ids = useId()
  const inputId = `${ids}-input`
  const listboxId = `${ids}-listbox`
  const optionId = (index: number) => `${ids}-option-${index}`

  const [text, setText] = useState('')
  const [query, setQuery] = useState('')
  const [open, setOpen] = useState(false)
  const [highlighted, setHighlighted] = useState(NO_HIGHLIGHT)
  const [selected, setSelected] = useState(false)
  const [shownAddress, setShownAddress] = useState<FoundAddress>()
  const suggestions = useAddressSuggestions(query)

  const options = suggestions.response?.addresses ?? []
  const expanded = open && options.length > 0
  const highlightedOption = expanded ? options[highlighted] : undefined
  const message = messageKey(suggestions)

  if (address !== shownAddress) {
    setShownAddress(address)
    if (address) {
      show(address)
    } else if (selected) {
      clear()
    }
  }

  function closeList(): void {
    setOpen(false)
    setHighlighted(NO_HIGHLIGHT)
  }

  function select(option: FoundAddress): void {
    onSelect(option)
    show(option)
  }

  function show({ formatted }: FoundAddress): void {
    setSelected(true)
    setText(formatted)
    setQuery('')
    closeList()
  }

  function clear(): void {
    setSelected(false)
    setText('')
  }

  function handleChange(event: ChangeEvent<HTMLInputElement>): void {
    if (selected) {
      setSelected(false)
      onEdit?.()
    }
    setText(event.target.value)
    setQuery(event.target.value)
    setOpen(true)
    setHighlighted(NO_HIGHLIGHT)
  }

  function moveHighlight(step: 1 | -1): void {
    if (options.length === 0) {
      return
    }
    const from = expanded ? highlighted : NO_HIGHLIGHT
    setOpen(true)
    setHighlighted(nextIndex(from, step, options.length))
  }

  function handleKeyDown(event: KeyboardEvent<HTMLInputElement>): void {
    const step = ARROW_STEPS[event.key]
    if (step !== undefined) {
      event.preventDefault()
      moveHighlight(step)
    } else if (event.key === 'Escape') {
      closeList()
    }
  }

  function handleSubmit(event: FormEvent<HTMLFormElement>): void {
    event.preventDefault()
    const address = highlightedOption ?? singleMatch(suggestions)
    if (address) {
      select(address)
    } else {
      setOpen(true)
    }
  }

  return (
    <form role="search" className="address-search" onSubmit={handleSubmit}>
      <label className="address-search__label" htmlFor={inputId}>
        {t('search.label')}
      </label>
      <input
        id={inputId}
        className="address-search__input"
        type="text"
        maxLength={MAX_QUERY_LENGTH}
        role="combobox"
        autoComplete="off"
        spellCheck={false}
        aria-autocomplete="list"
        aria-expanded={expanded}
        aria-controls={listboxId}
        aria-activedescendant={highlightedOption ? optionId(highlighted) : undefined}
        value={text}
        onChange={handleChange}
        onKeyDown={handleKeyDown}
        onBlur={closeList}
      />
      <ul id={listboxId} className="address-search__options" role="listbox" hidden={!expanded}>
        {expanded &&
          options.map((address, index) => (
            <li
              key={address.formatted}
              id={optionId(index)}
              className="address-search__option"
              role="option"
              aria-selected={index === highlighted}
              onMouseDown={(event) => event.preventDefault()}
              onClick={() => select(address)}
            >
              {address.formatted}
            </li>
          ))}
      </ul>
      <p className="address-search__message" aria-live="polite">
        {message && t(message)}
      </p>
    </form>
  )
}

function nextIndex(from: number, step: 1 | -1, count: number): number {
  if (from === NO_HIGHLIGHT) {
    return step === 1 ? 0 : count - 1
  }
  return (from + step + count) % count
}

function singleMatch({ status, response }: AddressSuggestions): FoundAddress | undefined {
  return status === 'answer' && response?.result === 'MATCH' ? response.addresses[0] : undefined
}

function messageKey({ status, response }: AddressSuggestions): MessageKey | undefined {
  switch (status) {
    case 'invalid':
      return 'search.invalidInput'
    case 'failed':
      return 'search.unavailable'
    case 'answer':
      return answerMessageKey(response?.result)
    default:
      return undefined
  }
}

function answerMessageKey(result: AddressSearchResponse['result'] | undefined): MessageKey | undefined {
  return result === undefined ? undefined : ANSWER_MESSAGES[result]
}
