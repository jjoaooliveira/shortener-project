import { Link, type LinkProps } from 'react-router'

import { buttonBase, type ButtonVariant, buttonVariants } from './buttonStyles'

interface ButtonLinkProps extends LinkProps {
  variant?: ButtonVariant
}

/** Goes to another screen, with the look of a button. */
export function ButtonLink({ variant = 'primary', className = '', ...props }: ButtonLinkProps) {
  return <Link {...props} className={`${buttonBase} ${buttonVariants[variant]} ${className}`} />
}
