/** Shared by the buttons and by the links that look like one. */
export const buttonBase =
  'inline-flex min-h-11 items-center justify-center gap-2 rounded-md border px-4 py-2 font-medium transition-colors'

export const buttonVariants = {
  primary: 'border-accent bg-accent text-white hover:bg-accent-strong',
  secondary: 'border-control bg-white text-ink hover:bg-page',
  danger: 'border-danger bg-danger text-white hover:bg-danger-strong',
  ghost: 'border-transparent bg-transparent text-accent hover:bg-accent-soft',
}

export type ButtonVariant = keyof typeof buttonVariants
