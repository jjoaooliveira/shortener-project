import { createContext, use } from 'react'

/** Shows a short confirmation for a few seconds. Errors belong in ErrorNotice, which does not disappear. */
export type ShowToast = (message: string) => void

export const ToastContext = createContext<ShowToast | undefined>(undefined)

export function useToast(): ShowToast {
  const showToast = use(ToastContext)
  if (!showToast) {
    throw new Error('useToast must be used inside ToastProvider')
  }
  return showToast
}
