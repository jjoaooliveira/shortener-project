import type { UseQueryResult } from '@tanstack/react-query'
import { type RefObject, useEffect, useRef, useState } from 'react'

interface LoadFailureOptions {
  /** Gets the focus when a retry works, since the button that had it is gone. */
  focusAfterRetry: RefObject<HTMLElement | null>
  /** What the query is loading, when that changes: the failure of one page is not the failure of another. */
  scope?: unknown
}

/**
 * The failure to show for a query. Without data, the query forgets its error as soon as it is loading again; here the
 * error lasts until there is a result, so that the notice and its focused button do not leave the screen.
 */
export function useLoadFailure(
  { error, isPending, isPlaceholderData, refetch }: UseQueryResult<unknown>,
  { focusAfterRetry, scope }: LoadFailureOptions,
) {
  const [last, setLast] = useState<{ error: Error; scope: unknown }>()
  const retried = useRef(false)

  if (error && (last?.error !== error || last.scope !== scope)) {
    setLast({ error, scope })
  }
  // Data kept from another scope is not a result either.
  const failure = error ?? ((isPending || isPlaceholderData) && last?.scope === scope ? last?.error : undefined)

  useEffect(() => {
    if (failure || !retried.current) {
      return
    }
    retried.current = false
    // Only if the focus was lost with the button: the person may be somewhere else by now.
    if (document.activeElement === document.body) {
      focusAfterRetry.current?.focus()
    }
  }, [failure, focusAfterRetry])

  function retry() {
    retried.current = true
    void refetch()
  }

  return { failure, retry }
}
