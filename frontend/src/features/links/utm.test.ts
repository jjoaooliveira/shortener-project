import { describe, expect, it } from 'vitest'

import { applyUtm, readUtm, type UtmValues } from './utm'

const utm = (values: Partial<UtmValues>): UtmValues => ({
  utm_source: '',
  utm_medium: '',
  utm_campaign: '',
  utm_term: '',
  utm_content: '',
  ...values,
})

describe('applyUtm', () => {
  it.each([
    ['https://a.com', 'https://a.com?utm_source=x%20%26%20y'],
    ['https://a.com/?', 'https://a.com/?utm_source=x%20%26%20y'],
    ['https://a.com/p#top?x', 'https://a.com/p?utm_source=x%20%26%20y#top?x'],
    // The others stay exactly as they were.
    ['https://a.com/?flag&q=a%20b+c&q=2', 'https://a.com/?flag&q=a%20b+c&q=2&utm_source=x%20%26%20y'],
    ['https://a.com/?utm_source=old&id=1&utm_medium=old', 'https://a.com/?id=1&utm_source=x%20%26%20y'],
  ])('should change %s', (address, expected) => {
    expect(applyUtm(address, utm({ utm_source: 'x & y' }))).toBe(expected)
  })

  it('should remove every parameter', () => {
    expect(applyUtm('https://a.com/?utm_source=old#top', utm({}))).toBe('https://a.com/#top')
  })
})

describe('readUtm', () => {
  it('should read what the address has', () => {
    expect(readUtm('https://a.com/?utm_source=x%20y&id=1&utm_term=a+b')).toEqual(
      utm({ utm_source: 'x y', utm_term: 'a b' }),
    )
  })
})
