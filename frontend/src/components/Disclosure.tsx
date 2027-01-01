import { type ReactNode, useId } from 'react'

import { Button } from './Button'

interface DisclosureProps {
  label: string
  open: boolean
  onToggle: (open: boolean) => void
  children: ReactNode
}

/** A button that shows and hides what comes after it. The content is mounted only while open. */
export function Disclosure({ label, open, onToggle, children }: DisclosureProps) {
  const contentId = useId()

  return (
    <div>
      <Button
        variant="ghost"
        className="-ml-2 px-2"
        aria-expanded={open}
        aria-controls={open ? contentId : undefined}
        onClick={() => onToggle(!open)}
      >
        <span aria-hidden="true" className={`transition-transform ${open ? 'rotate-90' : ''}`}>
          ›
        </span>
        {label}
      </Button>
      {open && (
        <div id={contentId} className="mt-2">
          {children}
        </div>
      )}
    </div>
  )
}
