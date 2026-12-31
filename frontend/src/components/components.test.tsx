import { act, fireEvent, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useState } from 'react'
import { afterEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../api/ApiError'
import { renderWithProviders } from '../test/render'
import { Button } from './Button'
import { Dialog } from './Dialog'
import { ErrorNotice } from './ErrorNotice'
import { TextField } from './TextField'
import { useToast } from './ToastContext'

function advance(milliseconds: number) {
  act(() => {
    vi.advanceTimersByTime(milliseconds)
  })
}

afterEach(() => {
  vi.useRealTimers()
})

describe('Button', () => {
  it('should not submit the form again while loading, and should keep the focus', async () => {
    const onSubmit = vi.fn((event: React.SubmitEvent) => event.preventDefault())
    const form = (loading: boolean) => (
      <form onSubmit={onSubmit}>
        <Button type="submit" loading={loading}>
          Salvar
        </Button>
      </form>
    )
    const { rerender } = render(form(false))
    await userEvent.click(screen.getByRole('button'))

    rerender(form(true))
    await userEvent.click(screen.getByRole('button'))

    expect(onSubmit).toHaveBeenCalledOnce()
    expect(screen.getByRole('button')).toHaveFocus()
  })
})

describe('TextField', () => {
  it('should tie the label, the error and the hint to the field', () => {
    render(<TextField label="Destino" hint="Comece com https://" error="Informe o destino" />)

    const field = screen.getByRole('textbox', { name: 'Destino' })
    expect(field).toBeInvalid()
    expect(field).toHaveAccessibleDescription('Informe o destino Comece com https://')
  })
})

describe('Dialog', () => {
  function Example({ busy = false }: { busy?: boolean }) {
    const [open, setOpen] = useState(false)
    return (
      <>
        <Button onClick={() => setOpen(true)}>Abrir</Button>
        <Dialog open={open} onClose={() => setOpen(false)} title="Excluir link" busy={busy}>
          <Button>Cancelar</Button>
        </Dialog>
      </>
    )
  }
  const pressEsc = () => fireEvent(screen.getByRole('dialog'), new Event('cancel', { cancelable: true }))

  it('should open with its title and close with Esc', async () => {
    render(<Example />)
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'Abrir' }))
    expect(screen.getByRole('dialog', { name: 'Excluir link' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Cancelar' })).toHaveFocus()

    pressEsc()
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })

  it('should ignore Esc while busy', async () => {
    render(<Example busy />)
    await userEvent.click(screen.getByRole('button', { name: 'Abrir' }))

    pressEsc()

    expect(screen.getByRole('dialog')).toBeInTheDocument()
  })

  it('should tell the parent when the browser closes it anyway', async () => {
    render(<Example busy />)
    await userEvent.click(screen.getByRole('button', { name: 'Abrir' }))

    act(() => screen.getByRole<HTMLDialogElement>('dialog').close())

    expect(screen.queryByText('Excluir link')).not.toBeInTheDocument()
  })
})

describe('ErrorNotice', () => {
  it('should show the message, not the detail of the API, and try again', async () => {
    const onRetry = vi.fn()
    render(<ErrorNotice error={new ApiError('invalid', { status: 400, detail: 'Invalid address' })} onRetry={onRetry} />)

    expect(screen.getByRole('alert')).toHaveTextContent('Os dados enviados não são válidos.')
    await userEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }))

    expect(onRetry).toHaveBeenCalledOnce()
  })

  it('should hold the retry until the rate limit wait is over', () => {
    vi.useFakeTimers()
    const onRetry = vi.fn()
    render(<ErrorNotice error={new ApiError('rate-limited', { status: 429, retryAfterSeconds: 2 })} onRetry={onRetry} />)
    const retry = screen.getByRole('button', { name: 'Tentar de novo' })

    expect(screen.getByRole('alert')).toHaveTextContent('Aguarde 2 segundos')
    expect(retry).toHaveTextContent('Tentar de novo em 2 s')

    advance(1000)
    expect(retry).toHaveTextContent('Tentar de novo em 1 s')
    expect(retry).toHaveAttribute('aria-disabled', 'true')
    fireEvent.click(retry)
    expect(onRetry).not.toHaveBeenCalled()

    advance(1000)
    expect(retry).toHaveTextContent(/^Tentar de novo$/)
    expect(retry).not.toHaveAttribute('aria-disabled')
    fireEvent.click(retry)
    expect(onRetry).toHaveBeenCalledOnce()
  })

  it('should keep the focus and restart the wait when the retry fails by the rate limit', () => {
    vi.useFakeTimers()
    const notice = (error: ApiError) => <ErrorNotice error={error} onRetry={vi.fn()} />
    const { rerender } = render(notice(new ApiError('network')))
    const retry = screen.getByRole('button', { name: 'Tentar de novo' })
    act(() => retry.focus())

    rerender(notice(new ApiError('rate-limited', { status: 429, retryAfterSeconds: 3 })))
    expect(retry).toHaveTextContent('Tentar de novo em 3 s')
    expect(retry).toHaveFocus()

    advance(3000)
    rerender(notice(new ApiError('rate-limited', { status: 429, retryAfterSeconds: 5 })))
    expect(screen.getByRole('alert')).toHaveTextContent('Aguarde 5 segundos')
    expect(retry).toHaveTextContent('Tentar de novo em 5 s')
    expect(retry).toHaveFocus()
  })
})

describe('ToastProvider', () => {
  function Example() {
    const showToast = useToast()
    return <Button onClick={() => showToast('Link copiado')}>Copiar</Button>
  }

  it('should announce the message and remove it after a while', () => {
    vi.useFakeTimers()
    renderWithProviders(<Example />)

    fireEvent.click(screen.getByRole('button', { name: 'Copiar' }))
    expect(screen.getByText('Link copiado').closest('[aria-live="polite"]')).toBeInTheDocument()

    advance(5000)
    expect(screen.queryByText('Link copiado')).not.toBeInTheDocument()
  })
})
