import { useQuery } from '@tanstack/react-query'
import { useEffect, useRef, useState } from 'react'
import { useSearchParams } from 'react-router'

import type { ShortLink } from '../../api/client'
import { EmptyState } from '../../components/EmptyState'
import { ErrorNotice } from '../../components/ErrorNotice'
import { ExternalLink } from '../../components/ExternalLink'
import { LoadingIndicator } from '../../components/LoadingIndicator'
import { PageHeader } from '../../components/PageHeader'
import { useLoadFailure } from '../../components/useLoadFailure'
import { CopyButton } from './CopyButton'
import { CreateLinkForm } from './CreateLinkForm'
import { DeleteLinkDialog } from './DeleteLinkDialog'
import { EditLinkDialog } from './EditLinkDialog'
import { LinkItem } from './LinkItem'
import { linksPageQueryOptions } from './linksApi'
import { listSearch, parsePage } from './pageParam'
import { Pagination } from './Pagination'
import { QrCodeDialog } from './QrCodeDialog'
import { SearchForm } from './SearchForm'

export function LinksPage() {
  const [searchParams, setSearchParams] = useSearchParams()
  const page = parsePage(searchParams.get('page'))
  const search = (searchParams.get('search') ?? '').trim()
  const query = useQuery(linksPageQueryOptions(page, search))
  const { data, dataUpdatedAt, isPending, isFetching, isPlaceholderData } = query

  const [created, setCreated] = useState<ShortLink>()
  const [editing, setEditing] = useState<ShortLink>()
  const [showingQrCode, setShowingQrCode] = useState<ShortLink>()
  const [deleting, setDeleting] = useState<ShortLink>()
  const listHeadingRef = useRef<HTMLHeadingElement>(null)
  const [focusList, setFocusList] = useState(0)
  const [saves, setSaves] = useState(0)
  const { failure, retry } = useLoadFailure(query, { focusAfterRetry: listHeadingRef, scope: listSearch(page, search) })

  // Runs after the dialog has closed: the button that opened it left the list with its link.
  useEffect(() => {
    if (focusList > 0) {
      listHeadingRef.current?.focus()
    }
  }, [focusList])

  // An edited link may no longer match the search, and then its button is gone as well.
  useEffect(() => {
    if (saves > 0 && document.activeElement === document.body) {
      listHeadingRef.current?.focus()
    }
  }, [saves])

  const lastPage = data && !isPlaceholderData ? Math.max(1, data.page.totalPages) : undefined
  const pastEnd = lastPage !== undefined && page > lastPage

  useEffect(() => {
    // Only with a fresh answer. It only ever goes to a lower page, so it cannot loop.
    if (pastEnd && !isFetching) {
      setSearchParams(listSearch(lastPage, search), { replace: true })
    }
  }, [pastEnd, isFetching, lastPage, search, setSearchParams])

  function forget(link: ShortLink) {
    setCreated((current) => (current?.id === link.id ? undefined : current))
    setFocusList((count) => count + 1)
  }

  const links = data?._embedded?.resourceDTOList ?? []
  const empty = data !== undefined && data.page.totalElements === 0

  function list() {
    if ((!data || isPlaceholderData) && failure) {
      return null
    }
    if (isPending || !data || pastEnd || (isPlaceholderData && links.length === 0)) {
      return <LoadingIndicator label="Carregando seus links…" />
    }
    if (empty && search) {
      return (
        <EmptyState
          title="Nenhum link encontrado"
          description={`Nenhum título, código ou destino contém “${search}”.`}
        />
      )
    }
    if (empty) {
      return <EmptyState title="Nenhum link ainda" description="Crie o primeiro com o formulário acima." />
    }
    return (
      <>
        <ul aria-busy={isPlaceholderData} className={`grid gap-3 ${isPlaceholderData ? 'opacity-60' : ''}`}>
          {links.map((link) => (
            <LinkItem
              key={link.id}
              link={link}
              loadedAt={dataUpdatedAt}
              onShowQrCode={setShowingQrCode}
              onEdit={setEditing}
              onDelete={setDeleting}
            />
          ))}
        </ul>
        {data.page.totalPages > 1 && <Pagination page={page} totalPages={data.page.totalPages} search={search} />}
      </>
    )
  }

  const createdUrl = created?._links.short?.href

  return (
    <>
      <PageHeader title="Seus links" />
      <CreateLinkForm
        onCreated={(link) => {
          setCreated(link)
          // The newest link is at the top of the first page, and may not match the search.
          if (page !== 1 || search) {
            setSearchParams('')
          }
        }}
      />

      {created && createdUrl && (
        <section aria-label="Link criado" className="mt-4 rounded-lg border-2 border-accent bg-accent-soft p-4">
          <h2 className="font-semibold">Link criado</h2>
          <p className="mt-1 text-lg">
            <ExternalLink href={createdUrl} className="text-accent" />
          </p>
          <div className="mt-3 flex flex-wrap gap-2">
            <CopyButton key={created.id} text={createdUrl} label="Copiar novo link" variant="primary" />
          </div>
        </section>
      )}

      <section aria-labelledby="links-heading" className="mt-8">
        <h2 id="links-heading" ref={listHeadingRef} tabIndex={-1} className="mb-3 text-xl font-semibold">
          Links criados
        </h2>
        <SearchForm
          search={search}
          onSearch={(text) => {
            if (text === search && page === 1) {
              void query.refetch()
            } else {
              setSearchParams(listSearch(1, text))
            }
          }}
        />
        {failure && <ErrorNotice error={failure} onRetry={retry} retrying={isFetching} className="mb-3" />}
        {list()}
      </section>

      <QrCodeDialog link={showingQrCode} onClose={() => setShowingQrCode(undefined)} />
      <EditLinkDialog
        link={editing}
        onClose={() => setEditing(undefined)}
        onSaved={(saved) => {
          setEditing(undefined)
          setCreated((current) => (current?.id === saved.id ? saved : current))
          setSaves((count) => count + 1)
        }}
        onGone={(link) => {
          setEditing(undefined)
          forget(link)
        }}
      />
      <DeleteLinkDialog
        link={deleting}
        onClose={() => setDeleting(undefined)}
        onDeleted={(link) => {
          setDeleting(undefined)
          forget(link)
        }}
      />
    </>
  )
}
