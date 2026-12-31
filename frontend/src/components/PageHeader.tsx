import type { ReactNode, Ref } from 'react'

interface PageHeaderProps {
  /** Also names the browser tab. */
  title: string
  action?: ReactNode
  /** To move the focus to the title. */
  headingRef?: Ref<HTMLHeadingElement>
}

export function PageHeader({ title, action, headingRef }: PageHeaderProps) {
  return (
    <div className="mb-6 flex flex-wrap items-center justify-between gap-3">
      <title>{`${title} · Encurtador de URLs`}</title>
      <h1 ref={headingRef} tabIndex={headingRef ? -1 : undefined} className="text-2xl font-semibold">
        {title}
      </h1>
      {action}
    </div>
  )
}
