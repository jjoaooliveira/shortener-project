import { vi } from 'vitest'

type Handler = (request: Request) => Response | Promise<Response>

/**
 * Answers the calls to the API and returns the requests received, in order. Keys are "METHOD /path", without the
 * query string: `stubApi({ 'GET /api/customers/me': () => json(testCustomer) })`. Other calls fail the request.
 */
export function stubApi(handlers: Record<string, Handler>): Request[] {
  const requests: Request[] = []

  vi.stubGlobal('fetch', async (input: RequestInfo | URL, init?: RequestInit) => {
    const request = new Request(input, init)
    const key = `${request.method} ${new URL(request.url).pathname}`
    const handler = handlers[key]
    if (!handler) {
      throw new Error(`No handler for ${key}`)
    }
    // A copy, so that the test and the handler can both read the body.
    requests.push(request.clone())
    return handler(request)
  })
  return requests
}

export function json(body: unknown, init: ResponseInit = {}): Response {
  return new Response(JSON.stringify(body), {
    ...init,
    headers: { 'Content-Type': 'application/hal+json', ...(init.headers as Record<string, string> | undefined) },
  })
}

export function problem(status: number, detail: string, field?: string): Response {
  return json({ title: 'Error', status, detail, field }, { status, headers: { 'Content-Type': 'application/problem+json' } })
}

export function rateLimited(retryAfterSeconds: number): Response {
  return json(
    { timestamp: '2026-01-01T00:00:00Z', status: 429, error: 'Too Many Requests', path: '/api' },
    { status: 429, headers: { 'Retry-After': String(retryAfterSeconds) } },
  )
}
