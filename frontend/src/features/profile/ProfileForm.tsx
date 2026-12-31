import { useMutation, useQueryClient } from '@tanstack/react-query'
import { type SubmitEvent, useRef, useState } from 'react'

import { toApiError } from '../../api/ApiError'
import { api, type Customer, unwrap } from '../../api/client'
import { customerQueryOptions } from '../../api/customer'
import { Button } from '../../components/Button'
import { ErrorNotice } from '../../components/ErrorNotice'
import { TextField } from '../../components/TextField'
import { useToast } from '../../components/ToastContext'
import { REFUSED_NAME, validateName } from './validateName'

export function ProfileForm({ customer }: { customer: Customer }) {
  const queryClient = useQueryClient()
  const showToast = useToast()
  const inputRef = useRef<HTMLInputElement>(null)
  // Only what the person changed. Without it the field follows the stored name, also when it is loaded again.
  const [draft, setDraft] = useState<string>()
  const [validationError, setValidationError] = useState<string>()

  const storedName = customer.name
  const name = draft ?? storedName
  const changed = name.trim() !== storedName.trim()

  const update = useMutation({
    // Only the name: the API does not change the e-mail.
    mutationFn: (newName: string) => unwrap(api.PATCH('/api/customers/me', { body: { name: newName } })),
    onSuccess: async (saved) => {
      // A load still on the way could bring the old name back.
      await queryClient.cancelQueries({ queryKey: customerQueryOptions.queryKey })
      queryClient.setQueryData(customerQueryOptions.queryKey, saved)
      setDraft(undefined)
      showToast('Nome atualizado.')
      // The button becomes disabled and would lose the focus.
      inputRef.current?.focus()
    },
  })

  const failure = update.error ? toApiError(update.error) : undefined
  const rejected = failure?.kind === 'invalid'

  function handleChange(value: string) {
    setDraft(value === storedName ? undefined : value)
    setValidationError(undefined)
    // What the API said about the previous value no longer applies. A 429 and the like stay on the screen.
    if (rejected) {
      update.reset()
    }
  }

  function handleSubmit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault()
    if (update.isPending || !changed) {
      return
    }
    const problem = validateName(name)
    setValidationError(problem)
    if (problem) {
      update.reset()
      inputRef.current?.focus()
      return
    }
    update.mutate(name.trim())
  }

  return (
    <div className="max-w-lg rounded-md border border-line bg-white p-4 sm:p-6">
      <dl className="mb-4">
        <dt className="font-medium">E-mail</dt>
        <dd className="text-muted wrap-anywhere">{customer.email}</dd>
      </dl>
      <form onSubmit={handleSubmit} noValidate>
        <TextField
          ref={inputRef}
          label="Nome"
          name="name"
          autoComplete="name"
          required
          readOnly={update.isPending}
          value={name}
          onChange={(event) => handleChange(event.target.value)}
          error={validationError ?? (rejected ? REFUSED_NAME : undefined)}
        />
        {failure && !rejected && <ErrorNotice error={failure} className="mt-4" />}
        <Button type="submit" className="mt-4 w-full sm:w-auto" loading={update.isPending} disabled={!changed}>
          Salvar nome
        </Button>
      </form>
    </div>
  )
}
