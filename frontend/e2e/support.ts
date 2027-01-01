import { randomUUID } from 'node:crypto'
import { join } from 'node:path'

import { type APIRequestContext, type BrowserContext, expect, type Page } from '@playwright/test'

const mailpit = 'http://localhost:8025/api/v1'

export interface Account {
  username: string
  email: string
  password: string
}

/** A different account in each run. Nothing is deleted afterwards. */
export function newAccount(): Account {
  const username = `e2e-${Date.now()}-${randomUUID().slice(0, 8)}`
  return { username, email: `${username}@example.com`, password: `Pw-${randomUUID()}` }
}

/**
 * Starts on the login screen of the application and ends back in it, signed in. The link of the e-mail opens in
 * emailPage, which then receives the login: here the same tab by default, but a mail client opens another one.
 */
export async function register(
  page: Page,
  request: APIRequestContext,
  { username, email, password }: Account,
  emailPage = page,
) {
  await page.getByRole('button', { name: 'Entrar' }).click()
  await page.getByRole('link', { name: 'Register' }).click()
  await page.getByRole('textbox', { name: 'Username' }).fill(username)
  await page.getByRole('textbox', { name: 'Email' }).fill(email)
  await page.getByRole('textbox', { name: 'First name' }).fill('Ana')
  await page.getByRole('textbox', { name: 'Last name' }).fill('Teste')
  await page.getByRole('button', { name: 'Register' }).click()
  await expect(page.getByRole('heading', { name: 'Email verification' })).toBeVisible()

  // The same browser: the link continues the registration that is under way.
  await emailPage.goto(await verificationLink(request, email))
  await expect(emailPage.getByRole('heading', { name: 'Update password' })).toBeVisible()
  await emailPage.locator('#password-new').fill(password)
  await emailPage.locator('#password-confirm').fill(password)
  await emailPage.getByRole('button', { name: 'Submit' }).click()
}

async function verificationLink(request: APIRequestContext, email: string): Promise<string> {
  let id: string | undefined
  await expect
    .poll(
      async () => {
        const response = await request.get(`${mailpit}/search`, { params: { query: `to:${email}` } })
        const found = (await response.json()) as { messages: { ID: string }[] }
        id = found.messages[0]?.ID
        return id
      },
      { message: `the verification e-mail for ${email} did not reach Mailpit`, timeout: 20_000 },
    )
    .toBeDefined()

  const message = (await (await request.get(`${mailpit}/message/${id}`)).json()) as { Text: string }
  const link = /http:\/\/localhost:8180\/\S+\/action-token\?\S+/.exec(message.Text)?.[0]
  expect(link, 'verification link in the e-mail').toBeDefined()
  return link!
}

/** Collects every token the provider hands to the page, to look for them later. */
export function collectTokens(context: BrowserContext): string[] {
  const tokens: string[] = []
  context.on('response', (response) => {
    if (!response.url().endsWith('/protocol/openid-connect/token') || !response.ok()) {
      return
    }
    void response
      .json()
      .then((body: Record<string, unknown>) => {
        for (const name of ['access_token', 'refresh_token', 'id_token']) {
          const token = body[name]
          if (typeof token === 'string') {
            tokens.push(token)
          }
        }
      })
      // The page may be gone before the body is read.
      .catch(() => undefined)
  })
  return tokens
}

export async function expectNoStoredTokens(page: Page, tokens: string[]) {
  // Without a captured token the search below would prove nothing.
  expect(tokens.length, 'tokens seen in the answers of the provider').toBeGreaterThan(0)
  const stored = await page.evaluate(() => JSON.stringify([{ ...localStorage }, { ...sessionStorage }]))
  for (const token of tokens) {
    expect(stored.includes(token), 'a token is in the browser storage').toBe(false)
  }
  // Any JWT, also one that was not captured.
  expect(stored).not.toMatch(/eyJ[\w-]+\.eyJ|access_token|refresh_token|id_token/)
}

export async function expectRedirect(request: APIRequestContext, shortUrl: string, destination: string) {
  // Not followed: the destination does not have to exist, and the test does not depend on the internet.
  const response = await request.get(shortUrl, { maxRedirects: 0 })
  expect(response.status()).toBe(302)
  expect(response.headers()['location']).toBe(destination)
}

export async function expectNoHorizontalScroll(page: Page) {
  await expect
    .poll(() => page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth), {
      message: 'pixels of horizontal scroll',
    })
    .toBe(0)
}

/** Only when E2E_SHOTS_DIR is set, to look at the screens. */
export async function screenshot(page: Page, name: string) {
  const directory = process.env.E2E_SHOTS_DIR
  if (directory) {
    await page.screenshot({ path: join(directory, `${name}.png`), fullPage: true, animations: 'disabled' })
  }
}
