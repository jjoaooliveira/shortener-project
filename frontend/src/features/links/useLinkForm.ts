import { useRef, useState } from 'react'

import type { ApiError } from '../../api/ApiError'
import { findProblems, INCOMPLETE_DATE, type LinkField, type LinkProblems, type LinkValues, refusalOf } from './linkValues'

const order: LinkField[] = ['address', 'alias', 'title', 'expiresAt']

interface LinkFormOptions {
  initial: LinkValues
  /** Why the last request failed. */
  error?: ApiError
  /** Forgets that failure. */
  onErrorObsolete: () => void
}

/** Values, problems and focus shared by the forms that create and edit a link. */
export function useLinkForm({ initial, error, onErrorObsolete }: LinkFormOptions) {
  const [values, setValues] = useState(initial)
  const [found, setFound] = useState<LinkProblems>({})
  const addressRef = useRef<HTMLInputElement>(null)
  const aliasRef = useRef<HTMLInputElement>(null)
  const titleRef = useRef<HTMLInputElement>(null)
  const expiresAtRef = useRef<HTMLInputElement>(null)
  const refused = refusalOf(error)

  function change(field: LinkField, value: string) {
    setValues((current) => ({ ...current, [field]: value }))
    setFound((current) => ({ ...current, [field]: undefined }))
    // What the API said about the previous value no longer applies. A 429 and the like stay on the screen.
    if (refused[field]) {
      onErrorObsolete()
    }
  }

  /** Whether the fields can be sent. Otherwise shows the problems and focuses the first. */
  function validate(fields: LinkField[]): boolean {
    const problems = findProblems(values, fields)
    // A date typed in part reads as empty, and the link would be saved without it.
    if (expiresAtRef.current?.validity.badInput) {
      problems.expiresAt = INCOMPLETE_DATE
    }
    setFound(problems)
    const first = order.find((field) => problems[field])
    if (first) {
      const inputs = { address: addressRef, alias: aliasRef, title: titleRef, expiresAt: expiresAtRef }
      inputs[first].current?.focus()
    }
    return first === undefined
  }

  return {
    values,
    change,
    validate,
    reset: () => setValues(initial),
    problems: { ...refused, ...withoutEmpty(found) },
    /** The failure, when it is not about one of the fields. */
    notice: Object.keys(refused).length === 0 ? error : undefined,
    addressRef,
    aliasRef,
    titleRef,
    expiresAtRef,
  }
}

function withoutEmpty(problems: LinkProblems): LinkProblems {
  return Object.fromEntries(Object.entries(problems).filter(([, problem]) => problem))
}
