import type { ReactNode } from 'react'

interface PageHeaderProps {
  /** Also names the browser tab. */
  title: string
  action?: ReactNode
}

export function PageHeader({ title, action }: PageHeaderProps) {
  return (
    <div className="mb-6 flex flex-wrap items-center justify-between gap-3">
      <title>{`${title} · Encurtador de URLs`}</title>
      <h1 className="text-2xl font-semibold">{title}</h1>
      {action}
    </div>
  )
}
