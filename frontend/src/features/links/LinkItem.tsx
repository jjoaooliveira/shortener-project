import type { ShortLink } from '../../api/client'
import { Button } from '../../components/Button'
import { CopyButton } from './CopyButton'
import { ExternalLink } from './ExternalLink'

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
  const shortUrl = link._links.short?.href

  return (
    <li className="min-w-0 rounded-lg border border-line bg-white p-4">
      {link.title && <h3 className="mb-1 text-lg font-semibold wrap-anywhere">{link.title}</h3>}
      <p className="font-semibold">
        {shortUrl ? <ExternalLink href={shortUrl} className="text-accent" /> : link.code}
      </p>
      <p className="mt-1">
        <span className="text-muted">Destino: </span>
        <ExternalLink href={link.address} />
      </p>
      <p className="mt-1 text-sm text-muted">
        Criado em <time dateTime={link.createdAt}>{dateFormat.format(new Date(link.createdAt))}</time>
        {link.expiresAt && <Expiration expiresAt={link.expiresAt} loadedAt={loadedAt} />}
      </p>
      {/* On a narrow screen the buttons take two lines of two. */}
      <div className="mt-3 flex flex-wrap gap-2 max-sm:[&>button]:flex-[1_1_40%] max-sm:[&>button]:px-2">
        {shortUrl && (
          <>
            <CopyButton text={shortUrl} label={`Copiar link ${link.code}`} />
            <Button variant="secondary" aria-label={`QR code do link ${link.code}`} onClick={() => onShowQrCode(link)}>
              QR code
            </Button>
          </>
        )}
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
