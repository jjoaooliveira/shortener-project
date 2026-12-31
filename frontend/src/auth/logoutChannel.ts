import { userManager } from './userManager'

const CHANNEL_NAME = 'shortener-logout'

export interface LogoutChannel {
  /** Tells the other tabs that this person is leaving. Never fails: the logout has to go on without it. */
  announce: () => Promise<void>
  close: () => void
}

/**
 * Connects the tabs of this origin, so that a logout in one of them reaches the others. Tabs of another person ignore
 * it, because their session in the provider goes on. A tab without a user obeys it, as it may be restoring that very
 * session. Where the browser has no BroadcastChannel, each tab keeps its session until the provider refuses to renew it.
 */
export function openLogoutChannel(onLogout: () => void): LogoutChannel {
  const channel = createChannel()

  async function receive(leaving: unknown) {
    const user = await userManager.getUser()
    if (!user || (await fingerprint(user.profile.sub)) === leaving) {
      onLogout()
    }
  }
  channel?.addEventListener('message', ({ data }: MessageEvent<unknown>) => void receive(data))

  return {
    announce: async () => {
      try {
        const user = await userManager.getUser()
        if (channel && user) {
          channel.postMessage(await fingerprint(user.profile.sub))
        }
      } catch {
        // The other tabs find out at their next renewal.
      }
    },
    close: () => channel?.close(),
  }
}

function createChannel(): BroadcastChannel | undefined {
  try {
    return new BroadcastChannel(CHANNEL_NAME)
  } catch {
    return undefined
  }
}

/** Enough to compare two people without sending who they are. */
async function fingerprint(userId: string): Promise<string> {
  const digest = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(userId))
  return Array.from(new Uint8Array(digest), (byte) => byte.toString(16).padStart(2, '0')).join('')
}
