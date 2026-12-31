import { useEffect, useState } from 'react'

import { toApiError } from '../api/ApiError'
import { Button } from './Button'

export interface ErrorNoticeProps {
  /** What the query or mutation rejected with. */
  error: unknown
  /** Shows "Tentar de novo". After a 429 it does nothing until the wait is over. */
  onRetry?: () => void
  retrying?: boolean
  className?: string
}

export function ErrorNotice({ error, onRetry, retrying, className = '' }: ErrorNoticeProps) {
  const { message, retryAt = 0 } = toApiError(error)
  const [wait, setWait] = useState(() => startWait(retryAt))
  // Restarts the countdown for a new error. A key on the whole notice would replace the button and lose its focus.
  if (wait.retryAt !== retryAt) {
    setWait(() => startWait(retryAt))
  }
  const { initialSeconds, seconds } = wait
  const waiting = seconds > 0

  useEffect(() => {
    if (!waiting) {
      return
    }
    const timer = setInterval(() => setWait((current) => ({ ...current, seconds: secondsUntil(current.retryAt) })), 1000)
    return () => clearInterval(timer)
  }, [waiting, retryAt])

  return (
    <div className={`rounded-md border border-danger bg-danger-soft p-4 text-danger-strong ${className}`}>
      {/* The countdown stays out of the alert, or it would be announced every second. The key announces each new wait. */}
      <p key={retryAt} role="alert" className="wrap-anywhere">
        {message}
        {initialSeconds > 0 && ` Aguarde ${formatSeconds(initialSeconds)} para tentar de novo.`}
      </p>
      {onRetry && (
        <Button variant="secondary" className="mt-3" onClick={onRetry} aria-disabled={waiting} loading={retrying}>
          {/* The countdown is only visual: a focused button is announced when its name changes. */}
          <span>
            Tentar de novo
            {waiting && <span aria-hidden="true">{` em ${seconds} s`}</span>}
          </span>
        </Button>
      )}
    </div>
  )
}

function startWait(retryAt: number) {
  const seconds = secondsUntil(retryAt)
  return { retryAt, initialSeconds: seconds, seconds }
}

function secondsUntil(time: number): number {
  return Math.max(0, Math.ceil((time - Date.now()) / 1000))
}

function formatSeconds(seconds: number): string {
  return seconds === 1 ? '1 segundo' : `${seconds} segundos`
}
