import '@testing-library/jest-dom/vitest'

import { cleanup } from '@testing-library/react'
import { afterEach, beforeEach, vi } from 'vitest'

import { userManager } from '../auth/userManager'

beforeEach(() => {
  // No test reaches the network by accident: use stubApi to answer the calls.
  vi.stubGlobal('fetch', (input: RequestInfo | URL) => {
    const address = input instanceof Request ? input.url : input.toString()
    return Promise.reject(new Error(`Unexpected request to ${address}`))
  })
})

afterEach(async () => {
  cleanup()
  await userManager.removeUser()
  sessionStorage.clear()
  localStorage.clear()
  window.history.replaceState(null, '', '/app/')
})

// jsdom has the element but not its modal behavior.
if (!('showModal' in HTMLDialogElement.prototype)) {
  Object.assign(HTMLDialogElement.prototype, {
    showModal(this: HTMLDialogElement) {
      this.open = true
      this.querySelector<HTMLElement>('input, button, a[href], select, textarea')?.focus()
    },
    close(this: HTMLDialogElement) {
      if (this.open) {
        this.open = false
        this.dispatchEvent(new Event('close'))
      }
    },
  })
}
