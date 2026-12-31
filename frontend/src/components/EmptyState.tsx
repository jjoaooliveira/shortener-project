import type { ReactNode } from 'react'

interface EmptyStateProps {
  title: string
  description?: string
  action?: ReactNode
}

export function EmptyState({ title, description, action }: EmptyStateProps) {
  return (
    <div className="rounded-lg border border-dashed border-control bg-white px-4 py-10 text-center">
      <h2 className="text-lg font-semibold">{title}</h2>
      {description && <p className="mx-auto mt-1 max-w-prose text-muted">{description}</p>}
      {action && <div className="mt-5 flex justify-center">{action}</div>}
    </div>
  )
}
