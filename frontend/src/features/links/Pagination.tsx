import { Link } from 'react-router'

import { pageSearch } from './pageParam'

export function Pagination({ page, totalPages }: { page: number; totalPages: number }) {
  return (
    <nav aria-label="Paginação" className="mt-4 flex flex-wrap items-center justify-between gap-2">
      <PageLink page={page - 1} disabled={page <= 1}>
        Página anterior
      </PageLink>
      <p className="text-muted">
        Página {page} de {totalPages}
      </p>
      <PageLink page={page + 1} disabled={page >= totalPages}>
        Próxima página
      </PageLink>
    </nav>
  )
}

// Stays a link when disabled: swapping the element would drop the focus at the first or last page.
function PageLink({ page, disabled, children }: { page: number; disabled: boolean; children: string }) {
  return (
    <Link
      to={{ search: pageSearch(page) }}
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
