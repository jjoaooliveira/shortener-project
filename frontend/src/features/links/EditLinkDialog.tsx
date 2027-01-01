import { useMutation, useQueryClient } from '@tanstack/react-query'
import { type SubmitEvent, useState } from 'react'

import { type ApiError, toApiError } from '../../api/ApiError'
import { api, type LinkChanges, type ShortLink, unwrap } from '../../api/client'
import { Button } from '../../components/Button'
import { Dialog } from '../../components/Dialog'
import { ErrorNotice } from '../../components/ErrorNotice'
import { TextField } from '../../components/TextField'
import { useToast } from '../../components/ToastContext'
import { LinkFields } from './LinkFields'
import { type LinkValues, toInstant, toLocalDateTime } from './linkValues'
import { changedTheList, linksQueryKey } from './linksApi'
import { useLinkForm } from './useLinkForm'
import { UtmBuilder } from './UtmBuilder'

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
    mutationFn: ({ target, changes }: { target: ShortLink; changes: LinkChanges }) =>
      unwrap(api.PATCH('/api/resources/{id}', { params: { path: { id: target.id } }, body: changes })),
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

  function save(target: ShortLink, changes: LinkChanges) {
    update.mutate(
      { target, changes },
      {
        onSuccess: (saved) => {
          update.reset()
          onSaved(saved)
          showToast('Link atualizado.')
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
    <Dialog open={link !== undefined} onClose={close} title="Editar link" busy={update.isPending}>
      {link && (
        <EditForm
          link={link}
          saving={update.isPending}
          error={error}
          onCancel={close}
          onErrorObsolete={update.reset}
          onSave={(changes) => save(link, changes)}
        />
      )}
    </Dialog>
  )
}

interface EditFormProps {
  link: ShortLink
  saving: boolean
  error?: ApiError
  onCancel: () => void
  onErrorObsolete: () => void
  onSave: (changes: LinkChanges) => void
}

function EditForm({ link, saving, error, onCancel, onErrorObsolete, onSave }: EditFormProps) {
  const [initial] = useState<LinkValues>(() => ({
    address: link.address,
    alias: '',
    title: link.title ?? '',
    expiresAt: toLocalDateTime(link.expiresAt),
  }))
  const { values, problems, notice, change, validate, addressRef, titleRef, expiresAtRef } = useLinkForm({
    initial,
    error,
    onErrorObsolete,
  })

  function submit(event: SubmitEvent) {
    event.preventDefault()
    if (saving) {
      return
    }
    // Only what changed: an old link may have an address, or a date in the past, that would be refused today.
    const changed = (['address', 'title', 'expiresAt'] as const).filter(
      (field) => values[field].trim() !== initial[field].trim(),
    )
    if (!validate(changed)) {
      return
    }
    if (changed.length === 0) {
      onCancel()
      return
    }
    onSave({
      ...(changed.includes('address') && { address: values.address.trim() }),
      ...(changed.includes('title') && { title: values.title.trim() || null }),
      ...(changed.includes('expiresAt') && { expiresAt: values.expiresAt ? toInstant(values.expiresAt) : null }),
    })
  }

  return (
    <form noValidate onSubmit={submit}>
      <TextField
        ref={addressRef}
        label="Endereço de destino"
        type="url"
        autoComplete="off"
        className="mb-3"
        value={values.address}
        readOnly={saving}
        error={problems.address}
        onChange={(event) => change('address', event.target.value)}
      />
      <LinkFields
        values={values}
        problems={problems}
        readOnly={saving}
        onChange={change}
        titleRef={titleRef}
        expiresAtRef={expiresAtRef}
      />
      <div className="mt-3">
        <UtmBuilder
          address={values.address}
          readOnly={saving}
          onChange={(address) => change('address', address)}
        />
      </div>
      {notice && <ErrorNotice error={notice} className="mt-3" />}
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
