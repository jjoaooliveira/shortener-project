import { useState } from 'react'

import { Button, type ButtonProps } from '../../components/Button'
import { TextField } from '../../components/TextField'
import { useToast } from '../../components/ToastContext'

interface CopyButtonProps {
  text: string
  /** Accessible name, which tells this button from the others. */
  label: string
  variant?: ButtonProps['variant']
}

/** When the clipboard is missing or refuses, shows the text selected so that it can be copied by hand. */
export function CopyButton({ text, label, variant = 'secondary' }: CopyButtonProps) {
  const showToast = useToast()
  const [failed, setFailed] = useState(false)

  async function copy() {
    setFailed(false)
    try {
      // Absent outside a secure context: reading it then throws, and lands in the catch.
      await navigator.clipboard.writeText(text)
      showToast('Link copiado.')
    } catch {
      setFailed(true)
    }
  }

  return (
    <>
      <Button variant={variant} aria-label={label} onClick={() => void copy()}>
        Copiar
      </Button>
      {failed && (
        <div className="order-last w-full">
          <p role="alert" className="mb-2 text-sm text-danger">
            Não foi possível copiar automaticamente. Copie o endereço abaixo.
          </p>
          <TextField
            label="Link para copiar"
            value={text}
            readOnly
            autoFocus
            onFocus={(event) => event.currentTarget.select()}
          />
        </div>
      )}
    </>
  )
}
