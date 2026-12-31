import { useEffect, useState } from 'react'

import { toApiError } from '../api/ApiError'
import { Button } from './Button'

export interface ErrorNoticeProps {
  /** What the query or mutation rejected with. */
  error: unknown
  /** Shows "Tentar de novo". After a 429 it stays disabled until the wait is over. */
  onRetry?: () => void
  retrying?: boolean
  className?: string
}

export function ErrorNotice({ error, onRetry, retrying, className = '' }: ErrorNoticeProps) {
  const { message, retryAt } = toApiError(error)

  // The key restarts the countdown for each new error.
  return <Notice key={retryAt} {...{ message, retryAt, onRetry, retrying, className }} />
}

interface NoticeProps extends Omit<ErrorNoticeProps, 'error'> {
  message: string
  retryAt?: number
}

function Notice({ message, retryAt = 0, onRetry, retrying, className }: NoticeProps) {
  const [initialSeconds] = useState(() => secondsUntil(retryAt))
  const [seconds, setSeconds] = useState(initialSeconds)
  const waiting = seconds > 0

  useEffect(() => {
    if (!waiting) {
      return
    }
    const timer = setInterval(() => setSeconds(secondsUntil(retryAt)), 1000)
    return () => clearInterval(timer)
  }, [waiting, retryAt])

  return (
    <div className={`rounded-md border border-danger bg-danger-soft p-4 text-danger-strong ${className}`}>
      {/* The countdown stays out of the alert, or it would be announced every second. */}
      <p role="alert" className="wrap-anywhere">
        {message}
        {initialSeconds > 0 && ` Aguarde ${formatSeconds(initialSeconds)} para tentar de novo.`}
      </p>
      {onRetry && (
        <Button variant="secondary" className="mt-3" onClick={onRetry} disabled={waiting} loading={retrying}>
          {waiting ? `Tentar de novo em ${seconds} s` : 'Tentar de novo'}
        </Button>
      )}
    </div>
  )
}

function secondsUntil(time: number): number {
  return Math.max(0, Math.ceil((time - Date.now()) / 1000))
}

function formatSeconds(seconds: number): string {
  return seconds === 1 ? '1 segundo' : `${seconds} segundos`
}
