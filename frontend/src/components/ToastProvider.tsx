import { type ReactNode, useCallback, useEffect, useState } from 'react'

import { ToastContext } from './ToastContext'

const VISIBLE_FOR_MS = 5000

export function ToastProvider({ children }: { children: ReactNode }) {
  const [toast, setToast] = useState<{ message: string; id: number }>()

  // The id makes a repeated message a new element, which is announced again.
  const showToast = useCallback(
    (message: string) => setToast((previous) => ({ message, id: (previous?.id ?? 0) + 1 })),
    [],
  )

  useEffect(() => {
    if (!toast) {
      return
    }
    const timer = setTimeout(() => setToast(undefined), VISIBLE_FOR_MS)
    return () => clearTimeout(timer)
  }, [toast])

  return (
    <ToastContext value={showToast}>
      {children}
      {/* Always present: a live region added together with its text may not be announced. */}
      <div
        aria-live="polite"
        className="pointer-events-none fixed inset-x-0 bottom-0 z-10 flex justify-center p-4"
      >
        {toast && (
          <p key={toast.id} className="rounded-md bg-ink px-4 py-3 text-white shadow-lg wrap-anywhere">
            {toast.message}
          </p>
        )}
      </div>
    </ToastContext>
  )
}
