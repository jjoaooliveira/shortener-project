import { type ReactNode, useEffect, useEffectEvent, useId, useRef } from 'react'

export interface DialogProps {
  open: boolean
  /** Called when the person asks to close it, with Esc for example. The parent decides, by changing `open`. */
  onClose: () => void
  title: string
  /** Fields, text and buttons. Mounted only while open, so its state starts clean each time. */
  children: ReactNode
  /** Ignores Esc, for example while a request is running. */
  busy?: boolean
}

/** Modal on the native dialog, which traps the focus and gives it back when it closes. */
export function Dialog({ open, onClose, title, children, busy = false }: DialogProps) {
  const dialogRef = useRef<HTMLDialogElement>(null)
  const titleId = useId()

  useEffect(() => {
    const dialog = dialogRef.current
    if (!open || !dialog) {
      return
    }
    dialog.showModal()
    return () => dialog.close()
  }, [open])

  // A second Esc closes the dialog even when "cancel" was prevented, so the parent has to be told.
  const handleClose = useEffectEvent(() => {
    if (open && !dialogRef.current?.open) {
      onClose()
    }
  })
  useEffect(() => {
    const dialog = dialogRef.current
    const listener = () => handleClose()
    dialog?.addEventListener('close', listener)
    return () => dialog?.removeEventListener('close', listener)
  }, [])

  return (
    <dialog
      ref={dialogRef}
      aria-labelledby={titleId}
      onCancel={(event) => {
        event.preventDefault()
        if (!busy) {
          onClose()
        }
      }}
      className="m-auto w-[calc(100%-2rem)] max-w-lg rounded-lg border border-line bg-white p-5 text-ink shadow-xl backdrop:bg-ink/50 sm:p-6"
    >
      {open && (
        <>
          <h2 id={titleId} className="mb-4 text-xl font-semibold wrap-anywhere">
            {title}
          </h2>
          {children}
        </>
      )}
    </dialog>
  )
}
