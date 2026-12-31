interface LoadingIndicatorProps {
  label?: string
  fullPage?: boolean
}

export function LoadingIndicator({ label = 'Carregando…', fullPage = false }: LoadingIndicatorProps) {
  return (
    <div
      role="status"
      className={`flex items-center justify-center gap-3 p-6 text-muted ${fullPage ? 'min-h-dvh' : ''}`}
    >
      <span
        aria-hidden="true"
        className="size-5 animate-spin rounded-full border-2 border-accent border-t-transparent"
      />
      {label}
    </div>
  )
}
