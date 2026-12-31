/** What each service answers when it is ready. The 401 shows that nginx reaches the API. */
const services = [
  { name: 'frontend (nginx)', url: 'http://localhost:8080/app/', status: 200 },
  { name: 'API', url: 'http://localhost:8080/api/customers/me', status: 401 },
  { name: 'Keycloak', url: 'http://localhost:8180/realms/shortener/.well-known/openid-configuration', status: 200 },
  { name: 'Mailpit', url: 'http://localhost:8025/api/v1/info', status: 200 },
]

export default async function globalSetup() {
  const problems = await Promise.all(
    services.map(async ({ name, url, status }) => {
      try {
        const response = await fetch(url, { signal: AbortSignal.timeout(10_000) })
        return response.status === status ? undefined : `${name}: ${url} answered ${response.status}, not ${status}`
      } catch {
        return `${name}: ${url} did not answer`
      }
    }),
  )
  const failed = problems.filter((problem) => problem !== undefined)
  if (failed.length > 0) {
    throw new Error(
      `The application is not up:\n  ${failed.join('\n  ')}\n` +
        'Start it at the repository root with "docker compose up -d --build" and wait until it is healthy.',
    )
  }
}
