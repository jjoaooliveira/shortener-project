import { useMutation, useQueryClient } from '@tanstack/react-query'

import { toApiError } from '../../api/ApiError'
import { api, type ShortLink, unwrap } from '../../api/client'
import { Button } from '../../components/Button'
import { Dialog } from '../../components/Dialog'
import { ErrorNotice } from '../../components/ErrorNotice'
import { useToast } from '../../components/ToastContext'
import { changedTheList, linksQueryKey } from './linksApi'

interface DeleteLinkDialogProps {
  /** The dialog is open while there is one. */
  link?: ShortLink
  onClose: () => void
  /** The link is gone, deleted now or before. */
  onDeleted: (link: ShortLink) => void
}

export function DeleteLinkDialog({ link, onClose, onDeleted }: DeleteLinkDialogProps) {
  const queryClient = useQueryClient()
  const showToast = useToast()
  const remove = useMutation({
    mutationFn: (target: ShortLink) =>
      unwrap(api.DELETE('/api/resources/{id}', { params: { path: { id: target.id } } })),
    // Waits for the new list, so that the focus moves once the item has left it.
    onSettled: (_, failure) =>
      changedTheList(failure) ? queryClient.invalidateQueries({ queryKey: linksQueryKey }) : undefined,
  })
  const error = remove.error && remove.variables.id === link?.id ? remove.error : undefined

  function close() {
    if (!remove.isPending) {
      remove.reset()
    }
    onClose()
  }

  function finish(target: ShortLink, message: string) {
    remove.reset()
    onDeleted(target)
    showToast(message)
  }

  function confirm(target: ShortLink) {
    remove.mutate(target, {
      onSuccess: () => finish(target, 'Link excluído.'),
      onError: (failure) => {
        if (toApiError(failure).kind === 'not-found') {
          finish(target, 'Este link já não existe. A lista foi atualizada.')
        }
      },
    })
  }

  return (
    <Dialog open={link !== undefined} onClose={close} title="Excluir link" busy={remove.isPending}>
      {link && (
        <>
          <p className="wrap-anywhere">
            O link <strong>{link._links.short?.href ?? link.code}</strong> deixará de funcionar, e este
            endereço não poderá ser usado de novo. Não é possível desfazer.
          </p>
          {error && <ErrorNotice error={error} className="mt-3" />}
          <div className="mt-5 flex flex-wrap justify-end gap-2">
            <Button variant="secondary" onClick={close} disabled={remove.isPending}>
              Cancelar
            </Button>
            <Button variant="danger" loading={remove.isPending} onClick={() => confirm(link)}>
              Excluir
            </Button>
          </div>
        </>
      )}
    </Dialog>
  )
}
