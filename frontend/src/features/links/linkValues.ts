import type { ApiError } from '../../api/ApiError'
import { addressProblem } from './address'

/** Named as in the requests, which is how the API names the one it refuses. */
export type LinkField = 'address' | 'alias' | 'title' | 'expiresAt'

/** What is in the form. `expiresAt` is a local date and time, as in an input of type "datetime-local". */
export type LinkValues = Record<LinkField, string>
export type LinkProblems = Partial<Record<LinkField, string>>

/** Same limits as the server, in Code.java and Title.java. */
export const ALIAS_MAX_LENGTH = 50
export const TITLE_MAX_LENGTH = 120

export const INCOMPLETE_DATE = 'Complete a data e a hora, ou apague as duas.'

const checks: Record<LinkField, (value: string) => string | undefined> = {
  address: (value) => addressProblem(value.trim()),
  alias: (value) =>
    !value.trim() || /^[A-Za-z0-9_-]{3,50}$/.test(value.trim())
      ? undefined
      : 'Use de 3 a 50 letras sem acento, números, hífens ou sublinhados.',
  title: (value) =>
    value.trim().length > TITLE_MAX_LENGTH ? `Use um título de até ${TITLE_MAX_LENGTH} caracteres.` : undefined,
  expiresAt: (value) =>
    value && !(new Date(value).getTime() > Date.now()) ? 'Escolha uma data e hora no futuro.' : undefined,
}

/** A light check of some fields before sending; the server has the final word. */
export function findProblems(values: LinkValues, fields: LinkField[]): LinkProblems {
  const problems: LinkProblems = {}
  for (const field of fields) {
    const problem = checks[field](values[field])
    if (problem) {
      problems[field] = problem
    }
  }
  return problems
}

/** The API explains a refusal in English, so the page has its own words. */
const refusals: Record<LinkField, string> = {
  address:
    'O servidor recusou este endereço. Confira se ele está completo e usa http ou https. Endereços deste encurtador e de sites bloqueados não são aceitos.',
  alias: 'O servidor recusou este alias. Ele pode ser uma palavra reservada: tente outro.',
  title: 'O servidor recusou este título. Tente outro.',
  expiresAt: 'O servidor recusou esta data. Escolha uma data e hora no futuro.',
}

/** What to show next to a field. Empty when the failure is not about one of the fields, and goes in a notice. */
export function refusalOf(error: ApiError | undefined): LinkProblems {
  const field = error?.field
  if (!error || !isLinkField(field)) {
    return {}
  }
  if (error.kind === 'conflict') {
    return { [field]: 'Este alias já está em uso ou foi de um link excluído. Tente outro.' }
  }
  return error.kind === 'invalid' ? { [field]: refusals[field] } : {}
}

function isLinkField(field: string | undefined): field is LinkField {
  return field !== undefined && Object.hasOwn(refusals, field)
}

/** From the API to the input, which works in the local time zone and, here, in minutes. */
export function toLocalDateTime(instant: string | undefined): string {
  if (!instant) {
    return ''
  }
  const date = new Date(instant)
  const pad = (value: number, length = 2) => String(value).padStart(length, '0')
  return (
    `${pad(date.getFullYear(), 4)}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}` +
    `T${pad(date.getHours())}:${pad(date.getMinutes())}`
  )
}

export function toInstant(localDateTime: string): string {
  return new Date(localDateTime).toISOString()
}
