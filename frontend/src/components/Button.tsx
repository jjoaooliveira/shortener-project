import type { ComponentProps } from 'react'

import { buttonBase, type ButtonVariant, buttonVariants } from './buttonStyles'

export interface ButtonProps extends ComponentProps<'button'> {
  variant?: ButtonVariant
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
      className={`${buttonBase} cursor-pointer disabled:cursor-not-allowed disabled:opacity-60 aria-disabled:opacity-60 ${loading ? 'aria-disabled:cursor-progress' : 'aria-disabled:cursor-not-allowed'} ${buttonVariants[variant]} ${className}`}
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
