import type { ShortLink } from '../../api/client'
import { Button } from '../../components/Button'
import { CopyButton } from './CopyButton'
import { ExternalLink } from './ExternalLink'

const dateFormat = new Intl.DateTimeFormat('pt-BR', { dateStyle: 'short', timeStyle: 'short' })

interface LinkItemProps {
  link: ShortLink
  onEdit: (link: ShortLink) => void
  onDelete: (link: ShortLink) => void
}

export function LinkItem({ link, onEdit, onDelete }: LinkItemProps) {
  const shortUrl = link._links.short?.href

  return (
    <li className="min-w-0 rounded-lg border border-line bg-white p-4">
      <p className="font-semibold">
        {shortUrl ? <ExternalLink href={shortUrl} className="text-accent" /> : link.code}
      </p>
      <p className="mt-1">
        <span className="text-muted">Destino: </span>
        <ExternalLink href={link.address} />
      </p>
      <p className="mt-1 text-sm text-muted">
        Criado em <time dateTime={link.createdAt}>{dateFormat.format(new Date(link.createdAt))}</time>
      </p>
      {/* On a narrow screen the buttons share one line, with less padding at the sides. */}
      <div className="mt-3 flex flex-wrap gap-2 max-sm:[&>button]:flex-1 max-sm:[&>button]:px-2">
        {shortUrl && <CopyButton text={shortUrl} label={`Copiar link ${link.code}`} />}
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
