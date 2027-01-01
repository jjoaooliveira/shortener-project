/** Anything but a positive integer is page 1. The limit keeps the server's offset within its range. */
export function parsePage(value: string | null): number {
  return value !== null && /^[1-9]\d{0,6}$/.test(value) ? Number(value) : 1
}

/** The query string of a page of the list, with what is being searched. */
export function listSearch(page: number, search: string): string {
  const params = new URLSearchParams()
  if (search) {
    params.set('search', search)
  }
  if (page > 1) {
    params.set('page', String(page))
  }
  return params.size > 0 ? `?${params}` : ''
}
