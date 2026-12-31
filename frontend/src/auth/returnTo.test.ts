import { expect, it } from 'vitest'

import { safeReturnTo } from './returnTo'

it.each(['/', '/profile', '/?page=2&sort=code#top'])('should keep the internal path %s', (path) => {
  expect(safeReturnTo(path)).toBe(path)
})

it.each([
  'https://evil.example',
  '//evil.example',
  '/\\evil.example',
  '/\t/evil.example',
  '/.//evil.example',
  'javascript:alert(1)',
  'profile',
  '/auth/callback?code=1&state=2',
  '',
  undefined,
  { path: '/profile' },
])('should replace %j with the home page', (value) => {
  expect(safeReturnTo(value)).toBe('/')
})
