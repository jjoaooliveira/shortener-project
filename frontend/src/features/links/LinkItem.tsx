import { useLocation } from 'react-router'

import type { ShortLink } from '../../api/client'
import { Button } from '../../components/Button'
import { ButtonLink } from '../../components/ButtonLink'
import { ExternalLink } from '../../components/ExternalLink'
import { CopyButton } from './CopyButton'

const dateFormat = new Intl.DateTimeFormat('pt-BR', { dateStyle: 'short', timeStyle: 'short' })

interface LinkItemProps {
  link: ShortLink
  /** When the list came from the API, in milliseconds since the epoch. */
  loadedAt: number
  onShowQrCode: (link: ShortLink) => void
  onEdit: (link: ShortLink) => void
  onDelete: (link: ShortLink) => void
}

export function LinkItem({ link, loadedAt, onShowQrCode, onEdit, onDelete }: LinkItemProps) {
  // Lets the statistics come back to the same page and search.
  const { search: listSearch } = useLocation()
  const shortUrl = link._links.short?.href

  return (
    <li className="min-w-0 rounded-lg border border-line bg-white p-4">
      {link.title && <h3 className="mb-1 text-lg font-semibold wrap-anywhere">{link.title}</h3>}
      <p className="font-semibold">
        {shortUrl ? <ExternalLink href={shortUrl} className="text-accent" /> : link.code}
        {link.blocked && <BlockedTag />}
      </p>
      <p className="mt-1">
        <span className="text-muted">Destino: </span>
        <ExternalLink href={link.address} />
      </p>
      <p className="mt-1 text-sm text-muted">
        Criado em <time dateTime={link.createdAt}>{dateFormat.format(new Date(link.createdAt))}</time>
        {link.expiresAt && <Expiration expiresAt={link.expiresAt} loadedAt={loadedAt} />}
      </p>
      {/* On a narrow screen the buttons take two lines of two, and the last one a line of its own. */}
      <div className="mt-3 flex flex-wrap gap-2 max-sm:[&>:is(a,button)]:flex-[1_1_40%] max-sm:[&>:is(a,button)]:px-2">
        {shortUrl && (
          <>
            <CopyButton text={shortUrl} label={`Copiar link ${link.code}`} />
            <Button variant="secondary" aria-label={`QR code do link ${link.code}`} onClick={() => onShowQrCode(link)}>
              QR code
            </Button>
          </>
        )}
        <ButtonLink
          variant="secondary"
          to={`/links/${link.id}/statistics`}
          state={{ listSearch }}
          aria-label={`Estatísticas do link ${link.code}`}
        >
          Estatísticas
        </ButtonLink>
        <Button variant="secondary" aria-label={`Editar link ${link.code}`} onClick={() => onEdit(link)}>
          Editar
        </Button>
        <Button variant="ghost" aria-label={`Excluir link ${link.code}`} onClick={() => onDelete(link)}>
          Excluir
        </Button>
      </div>
    </li>
  )
}

function Expiration({ expiresAt, loadedAt }: { expiresAt: string; loadedAt: number }) {
  const date = new Date(expiresAt)
  const expired = date.getTime() <= loadedAt
  return (
    <>
      {' · '}
      <span className={expired ? 'font-semibold text-danger' : undefined}>
        {expired ? 'Expirou em ' : 'Expira em '}
        <time dateTime={expiresAt}>{dateFormat.format(date)}</time>
      </span>
    </>
  )
}

const BLOCKED_REASON = 'o destino não é permitido, e o link não funciona'

function BlockedTag() {
  return (
    <>
      {' '}
      <span
        title={`Bloqueado: ${BLOCKED_REASON}`}
        className="inline-block rounded-full border border-danger bg-danger-soft px-1.5 align-middle text-xs leading-4 font-medium text-danger-strong"
      >
        Bloqueado<span className="sr-only">: {BLOCKED_REASON}</span>
      </span>
    </>
  )
}
