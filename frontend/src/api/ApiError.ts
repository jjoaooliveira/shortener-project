export type ApiErrorKind =
  | 'network'
  | 'invalid'
  | 'unauthorized'
  | 'renewal'
  | 'forbidden'
  | 'not-found'
  | 'rate-limited'
  | 'server'
  | 'unexpected'

const messages: Record<ApiErrorKind, string> = {
  network: 'Não foi possível falar com o servidor. Verifique sua conexão.',
  invalid: 'Os dados enviados não são válidos.',
  unauthorized: 'Sua sessão terminou. Entre de novo para continuar.',
  renewal: 'Não foi possível confirmar sua sessão agora. Tente de novo em instantes.',
  forbidden: 'Você não tem permissão para fazer isso.',
  'not-found': 'Não encontramos o que você procura. Talvez tenha sido excluído.',
  'rate-limited': 'Muitas requisições em pouco tempo.',
  server: 'O servidor não conseguiu concluir a operação. Tente de novo em instantes.',
  unexpected: 'Algo deu errado.',
}

interface ApiErrorOptions {
  /** Replaces the text of the kind, when the screen can say something more useful. */
  message?: string
  status?: number
  detail?: string
  retryAfterSeconds?: number
  cause?: unknown
}

/** Every failure of an API call. `message` is ready to be shown, always in Portuguese and never taken from the API. */
export class ApiError extends Error {
  readonly kind: ApiErrorKind
  /** Absent when there was no response. */
  readonly status?: number
  /** The API's own explanation, when there is one. Not for the screen: it may be technical or in English. */
  readonly detail?: string
  /** When the request can be sent again, in milliseconds since the epoch. Only for "rate-limited". */
  readonly retryAt?: number

  constructor(
    kind: ApiErrorKind,
    { message = messages[kind], status, detail, retryAfterSeconds, cause }: ApiErrorOptions = {},
  ) {
    super(message, { cause })
    this.name = 'ApiError'
    this.kind = kind
    this.status = status
    this.detail = detail
    this.retryAt = retryAfterSeconds === undefined ? undefined : Date.now() + retryAfterSeconds * 1000
  }
}

/** Reads a failed response whose body openapi-fetch already parsed: a ProblemDetail, another JSON, text or nothing. */
export function errorFromResponse(response: Response, body: unknown): ApiError {
  const kind = kindOf(response.status)
  return new ApiError(kind, {
    status: response.status,
    detail: detailOf(body),
    retryAfterSeconds: kind === 'rate-limited' ? retryAfterSeconds(response) : undefined,
  })
}

export function toApiError(error: unknown): ApiError {
  if (error instanceof ApiError) {
    return error
  }
  // fetch reports every connection failure as a TypeError.
  return new ApiError(error instanceof TypeError ? 'network' : 'unexpected', { cause: error })
}

function kindOf(status: number): ApiErrorKind {
  switch (status) {
    case 400:
    case 422:
      return 'invalid'
    case 401:
      return 'unauthorized'
    case 403:
      return 'forbidden'
    case 404:
      return 'not-found'
    case 429:
      return 'rate-limited'
    default:
      return status >= 500 ? 'server' : 'unexpected'
  }
}

function detailOf(body: unknown): string | undefined {
  if (typeof body === 'object' && body !== null && 'detail' in body && typeof body.detail === 'string') {
    return body.detail || undefined
  }
  return undefined
}

function retryAfterSeconds(response: Response): number | undefined {
  const header = response.headers.get('Retry-After')
  if (!header) {
    return undefined
  }
  const seconds = /^\d+$/.test(header) ? Number(header) : (Date.parse(header) - Date.now()) / 1000
  return Number.isNaN(seconds) ? undefined : Math.max(0, seconds)
}
