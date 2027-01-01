import { useMutation, useQueryClient } from '@tanstack/react-query'
import { type SubmitEvent, useState } from 'react'

import { toApiError } from '../../api/ApiError'
import { api, type ShortLink, unwrap } from '../../api/client'
import { Button } from '../../components/Button'
import { Disclosure } from '../../components/Disclosure'
import { ErrorNotice } from '../../components/ErrorNotice'
import { TextField } from '../../components/TextField'
import { useToast } from '../../components/ToastContext'
import { LinkFields } from './LinkFields'
import { type LinkValues, toInstant } from './linkValues'
import { linksQueryKey } from './linksApi'
import { useLinkForm } from './useLinkForm'
import { UtmBuilder } from './UtmBuilder'

const emptyLink: LinkValues = { address: '', alias: '', title: '', expiresAt: '' }

export function CreateLinkForm({ onCreated }: { onCreated: (link: ShortLink) => void }) {
  const queryClient = useQueryClient()
  const showToast = useToast()
  const [optionsOpen, setOptionsOpen] = useState(false)
  const create = useMutation({
    mutationFn: ({ address, alias, title, expiresAt }: LinkValues) =>
      unwrap(
        api.POST('/api/resources', {
          body: {
            address: address.trim(),
            ...(alias.trim() && { alias: alias.trim() }),
            ...(title.trim() && { title: title.trim() }),
            ...(expiresAt && { expiresAt: toInstant(expiresAt) }),
          },
        }),
      ),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: linksQueryKey }),
  })
  const {
    values,
    problems,
    notice,
    change,
    validate,
    reset,
    addressRef,
    aliasRef,
    titleRef,
    expiresAtRef,
  } = useLinkForm({
    initial: emptyLink,
    error: create.error ? toApiError(create.error) : undefined,
    onErrorObsolete: create.reset,
  })

  function submit(event: SubmitEvent) {
    event.preventDefault()
    if (create.isPending) {
      return
    }
    create.reset()
    if (!validate(['address', 'alias', 'title', 'expiresAt'])) {
      return
    }
    create.mutate(values, {
      onSuccess: (link) => {
        reset()
        setOptionsOpen(false)
        onCreated(link)
        showToast('Link criado.')
      },
    })
  }

  function changeOptions(open: boolean) {
    setOptionsOpen(open)
    if (!open) {
      // Hidden values would be sent without the person seeing them.
      change('alias', '')
      change('title', '')
      change('expiresAt', '')
    }
  }

  return (
    <form noValidate onSubmit={submit} className="rounded-lg border border-line bg-white p-4 sm:p-5">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-start">
        <TextField
          ref={addressRef}
          label="Endereço de destino"
          hint="Comece com http:// ou https://"
          type="url"
          autoComplete="off"
          className="min-w-0 flex-1"
          value={values.address}
          readOnly={create.isPending}
          error={problems.address}
          onChange={(event) => change('address', event.target.value)}
        />
        <Button type="submit" loading={create.isPending} className="sm:mt-7">
          Criar link
        </Button>
      </div>
      <div className="mt-2">
        <Disclosure label="Mais opções" open={optionsOpen} onToggle={changeOptions}>
          <LinkFields
            withAlias
            values={values}
            problems={problems}
            readOnly={create.isPending}
            onChange={change}
            aliasRef={aliasRef}
            titleRef={titleRef}
            expiresAtRef={expiresAtRef}
          />
          <div className="mt-3">
            <UtmBuilder
              address={values.address}
              readOnly={create.isPending}
              onChange={(address) => change('address', address)}
            />
          </div>
        </Disclosure>
      </div>
      {notice && <ErrorNotice error={notice} className="mt-3" />}
    </form>
  )
}
