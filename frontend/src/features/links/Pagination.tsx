import { Link } from 'react-router'

import { listSearch } from './pageParam'

interface PaginationProps {
  page: number
  totalPages: number
  /** Kept when moving between pages. */
  search: string
}

export function Pagination({ page, totalPages, search }: PaginationProps) {
  return (
    <nav aria-label="Paginação" className="mt-4 flex flex-wrap items-center justify-between gap-2">
      <PageLink to={listSearch(page - 1, search)} disabled={page <= 1}>
        Página anterior
      </PageLink>
      <p className="text-muted">
        Página {page} de {totalPages}
      </p>
      <PageLink to={listSearch(page + 1, search)} disabled={page >= totalPages}>
        Próxima página
      </PageLink>
    </nav>
  )
}

// Stays a link when disabled: swapping the element would drop the focus at the first or last page.
function PageLink({ to, disabled, children }: { to: string; disabled: boolean; children: string }) {
  return (
    <Link
      to={{ search: to }}
      aria-disabled={disabled || undefined}
      onClick={(event) => {
        if (disabled) {
          event.preventDefault()
        }
      }}
      className="inline-flex min-h-11 items-center rounded-md border border-control bg-white px-4 py-2 font-medium hover:bg-page aria-disabled:cursor-not-allowed aria-disabled:opacity-60"
    >
      {children}
    </Link>
  )
}
