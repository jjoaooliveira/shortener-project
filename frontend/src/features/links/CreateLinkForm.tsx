import { useMutation, useQueryClient } from '@tanstack/react-query'
import { type SubmitEvent, useRef, useState } from 'react'

import { toApiError } from '../../api/ApiError'
import { api, type ShortLink, unwrap } from '../../api/client'
import { Button } from '../../components/Button'
import { ErrorNotice } from '../../components/ErrorNotice'
import { TextField } from '../../components/TextField'
import { useToast } from '../../components/ToastContext'
import { addressProblem, REFUSED_ADDRESS } from './address'
import { linksQueryKey } from './linksApi'

export function CreateLinkForm({ onCreated }: { onCreated: (link: ShortLink) => void }) {
  const queryClient = useQueryClient()
  const showToast = useToast()
  const inputRef = useRef<HTMLInputElement>(null)
  const [address, setAddress] = useState('')
  const [problem, setProblem] = useState<string>()
  const create = useMutation({
    mutationFn: (value: string) => unwrap(api.POST('/api/resources', { body: { address: value } })),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: linksQueryKey }),
  })
  const error = create.error ? toApiError(create.error) : undefined
  const refused = error?.kind === 'invalid'

  function submit(event: SubmitEvent) {
    event.preventDefault()
    if (create.isPending) {
      return
    }
    const value = address.trim()
    const found = addressProblem(value)
    setProblem(found)
    create.reset()
    if (found) {
      inputRef.current?.focus()
      return
    }
    create.mutate(value, {
      onSuccess: (link) => {
        setAddress('')
        onCreated(link)
        showToast('Link criado.')
      },
    })
  }

  return (
    <form noValidate onSubmit={submit} className="rounded-lg border border-line bg-white p-4 sm:p-5">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-start">
        <TextField
          ref={inputRef}
          label="Endereço de destino"
          hint="Comece com http:// ou https://"
          type="url"
          autoComplete="off"
          className="min-w-0 flex-1"
          value={address}
          readOnly={create.isPending}
          error={problem ?? (refused ? REFUSED_ADDRESS : undefined)}
          onChange={(event) => {
            setAddress(event.target.value)
            setProblem(undefined)
            if (refused) {
              create.reset()
            }
          }}
        />
        <Button type="submit" loading={create.isPending} className="sm:mt-7">
          Criar link
        </Button>
      </div>
      {error && !refused && <ErrorNotice error={error} className="mt-3" />}
    </form>
  )
}
