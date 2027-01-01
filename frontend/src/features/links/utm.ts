export const utmFields = [
  { name: 'utm_source', label: 'Origem', hint: 'De onde vem a visita. Exemplo: newsletter' },
  { name: 'utm_medium', label: 'Mídia', hint: 'O tipo de canal. Exemplo: email' },
  { name: 'utm_campaign', label: 'Campanha', hint: 'Exemplo: black-friday' },
  { name: 'utm_term', label: 'Termo', hint: 'Opcional: a palavra-chave paga.' },
  { name: 'utm_content', label: 'Conteúdo', hint: 'Opcional: distingue links da mesma campanha.' },
] as const

export type UtmName = (typeof utmFields)[number]['name']
export type UtmValues = Record<UtmName, string>

export function readUtm(address: string): UtmValues {
  const params = new URLSearchParams(split(address).query)
  return Object.fromEntries(utmFields.map(({ name }) => [name, params.get(name) ?? ''])) as UtmValues
}

/**
 * Replaces the UTM parameters of an address, removing the empty ones. Works on the text: URLSearchParams would write
 * the other parameters again in its own way, and some sites tell the difference.
 */
export function applyUtm(address: string, values: UtmValues): string {
  const { base, query, hash } = split(address)
  const kept = query.split('&').filter((part) => part && !isUtm(part))
  const added = utmFields
    .filter(({ name }) => values[name].trim())
    .map(({ name }) => `${name}=${encodeURIComponent(values[name])}`)
  const all = [...kept, ...added]
  return base + (all.length > 0 ? `?${all.join('&')}` : '') + hash
}

function isUtm(part: string): boolean {
  const [name] = [...new URLSearchParams(part).keys()]
  return utmFields.some((field) => field.name === name)
}

function split(address: string) {
  const hashAt = address.indexOf('#')
  const hash = hashAt < 0 ? '' : address.slice(hashAt)
  const rest = hashAt < 0 ? address : address.slice(0, hashAt)
  const queryAt = rest.indexOf('?')
  return queryAt < 0
    ? { base: rest, query: '', hash }
    : { base: rest.slice(0, queryAt), query: rest.slice(queryAt + 1), hash }
}
