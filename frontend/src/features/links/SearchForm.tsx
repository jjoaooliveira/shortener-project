import { type SubmitEvent, useRef, useState } from 'react'

import { Button } from '../../components/Button'
import { TextField } from '../../components/TextField'

/** Same limit as the server, in GetAllResources.java. */
const MAX_LENGTH = 255

interface SearchFormProps {
  /** What the list shows now. */
  search: string
  onSearch: (search: string) => void
}

/** Searches when submitted, and not on each key, to spare the rate limit. */
export function SearchForm({ search, onSearch }: SearchFormProps) {
  const inputRef = useRef<HTMLInputElement>(null)
  const [draft, setDraft] = useState({ search, text: search })
  // Follows the address, which also changes with the browser's back button.
  if (draft.search !== search) {
    setDraft({ search, text: search })
  }

  function submit(event: SubmitEvent) {
    event.preventDefault()
    const text = draft.text.trim()
    setDraft({ search, text })
    onSearch(text)
  }

  return (
    <form role="search" onSubmit={submit} className="mb-4 flex flex-wrap items-end gap-2">
      <TextField
        ref={inputRef}
        label="Buscar por título, código ou destino"
        type="search"
        autoComplete="off"
        maxLength={MAX_LENGTH}
        className="min-w-0 flex-1 basis-60"
        value={draft.text}
        onChange={(event) => setDraft({ search, text: event.target.value })}
      />
      <Button type="submit" variant="secondary">
        Buscar
      </Button>
      {search && (
        <Button
          variant="ghost"
          onClick={() => {
            setDraft({ search, text: '' })
            onSearch('')
            // This button leaves the screen.
            inputRef.current?.focus()
          }}
        >
          Limpar busca
        </Button>
      )}
    </form>
  )
}
