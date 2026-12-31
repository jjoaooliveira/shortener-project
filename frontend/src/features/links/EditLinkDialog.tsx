import { useMutation, useQueryClient } from '@tanstack/react-query'
import { type SubmitEvent, useRef, useState } from 'react'

import { toApiError } from '../../api/ApiError'
import { api, type ShortLink, unwrap } from '../../api/client'
import { Button } from '../../components/Button'
import { Dialog } from '../../components/Dialog'
import { ErrorNotice } from '../../components/ErrorNotice'
import { TextField } from '../../components/TextField'
import { useToast } from '../../components/ToastContext'
import { addressProblem, REFUSED_ADDRESS } from './address'
import { changedTheList, linksQueryKey } from './linksApi'

interface EditLinkDialogProps {
  /** The dialog is open while there is one. */
  link?: ShortLink
  onClose: () => void
  onSaved: (link: ShortLink) => void
  /** The link no longer exists. */
  onGone: (link: ShortLink) => void
}

export function EditLinkDialog({ link, onClose, onSaved, onGone }: EditLinkDialogProps) {
  const queryClient = useQueryClient()
  const showToast = useToast()
  const update = useMutation({
    mutationFn: ({ target, address }: { target: ShortLink; address: string }) =>
      unwrap(api.PATCH('/api/resources/{id}', { params: { path: { id: target.id } }, body: { address } })),
    // Waits for the new list, so that the dialog closes over up-to-date data.
    onSettled: (_, failure) =>
      changedTheList(failure) ? queryClient.invalidateQueries({ queryKey: linksQueryKey }) : undefined,
  })
  const error = update.error && update.variables.target.id === link?.id ? toApiError(update.error) : undefined

  function close() {
    if (!update.isPending) {
      update.reset()
    }
    onClose()
  }

  function save(target: ShortLink, address: string) {
    update.mutate(
      { target, address },
      {
        onSuccess: (saved) => {
          update.reset()
          onSaved(saved)
          showToast('Destino atualizado.')
        },
        onError: (failure) => {
          if (toApiError(failure).kind === 'not-found') {
            update.reset()
            onGone(target)
            showToast('Este link já não existe. A lista foi atualizada.')
          }
        },
      },
    )
  }

  return (
    <Dialog open={link !== undefined} onClose={close} title="Editar destino" busy={update.isPending}>
      {link && (
        <EditForm
          link={link}
          saving={update.isPending}
          error={error}
          onCancel={close}
          onChange={() => {
            if (error?.kind === 'invalid') {
              update.reset()
            }
          }}
          onSave={(address) => save(link, address)}
        />
      )}
    </Dialog>
  )
}

interface EditFormProps {
  link: ShortLink
  saving: boolean
  error?: ReturnType<typeof toApiError>
  onCancel: () => void
  onChange: () => void
  onSave: (address: string) => void
}

function EditForm({ link, saving, error, onCancel, onChange, onSave }: EditFormProps) {
  const inputRef = useRef<HTMLInputElement>(null)
  const [address, setAddress] = useState(link.address)
  const [problem, setProblem] = useState<string>()
  const refused = error?.kind === 'invalid'

  function submit(event: SubmitEvent) {
    event.preventDefault()
    if (saving) {
      return
    }
    const value = address.trim()
    const found = addressProblem(value)
    setProblem(found)
    if (found) {
      inputRef.current?.focus()
      return
    }
    onSave(value)
  }

  return (
    <form noValidate onSubmit={submit}>
      <TextField
        ref={inputRef}
        label="Novo endereço de destino"
        type="url"
        autoComplete="off"
        value={address}
        readOnly={saving}
        error={problem ?? (refused ? REFUSED_ADDRESS : undefined)}
        onChange={(event) => {
          setAddress(event.target.value)
          setProblem(undefined)
          onChange()
        }}
      />
      {error && !refused && <ErrorNotice error={error} className="mt-3" />}
      <div className="mt-5 flex flex-wrap justify-end gap-2">
        <Button variant="secondary" onClick={onCancel} disabled={saving}>
          Cancelar
        </Button>
        <Button type="submit" loading={saving}>
          Salvar
        </Button>
      </div>
    </form>
  )
}
