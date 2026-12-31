import type { ComponentProps } from 'react'

const variants = {
  primary: 'border-accent bg-accent text-white hover:bg-accent-strong',
  secondary: 'border-control bg-white text-ink hover:bg-page',
  danger: 'border-danger bg-danger text-white hover:bg-danger-strong',
  ghost: 'border-transparent bg-transparent text-accent hover:bg-accent-soft',
}

export interface ButtonProps extends ComponentProps<'button'> {
  variant?: keyof typeof variants
  /** Blocks new clicks while keeping the focus, which a disabled button would lose. So does `aria-disabled`. */
  loading?: boolean
}

export function Button({
  variant = 'primary',
  loading = false,
  type = 'button',
  className = '',
  onClick,
  children,
  'aria-disabled': ariaDisabled,
  ...props
}: ButtonProps) {
  const blocked = loading || ariaDisabled === true || ariaDisabled === 'true'

  return (
    <button
      {...props}
      type={type}
      aria-disabled={blocked || undefined}
      aria-busy={loading || undefined}
      onClick={(event) => {
        if (blocked) {
          // Also stops a form from being submitted twice.
          event.preventDefault()
          return
        }
        onClick?.(event)
      }}
      className={`inline-flex min-h-11 cursor-pointer items-center justify-center gap-2 rounded-md border px-4 py-2 font-medium transition-colors disabled:cursor-not-allowed disabled:opacity-60 aria-disabled:opacity-60 ${loading ? 'aria-disabled:cursor-progress' : 'aria-disabled:cursor-not-allowed'} ${variants[variant]} ${className}`}
    >
      {loading && (
        <span
          aria-hidden="true"
          className="size-4 shrink-0 animate-spin rounded-full border-2 border-current border-t-transparent"
        />
      )}
      {children}
    </button>
  )
}
