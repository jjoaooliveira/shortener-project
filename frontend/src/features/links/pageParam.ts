/** Anything but a positive integer is page 1. The limit keeps the server's offset within its range. */
export function parsePage(value: string | null): number {
  return value !== null && /^[1-9]\d{0,6}$/.test(value) ? Number(value) : 1
}

export function pageSearch(page: number): string {
  return page > 1 ? `?page=${page}` : ''
}
