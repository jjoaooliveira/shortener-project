import { isHttpUrl } from './httpUrl'

/** Clickable only for http and https: old records may hold addresses such as "javascript:". */
export function ExternalLink({ href, className = '' }: { href: string; className?: string }) {
  if (!isHttpUrl(href)) {
    return <span className={`wrap-anywhere ${className}`}>{href}</span>
  }
  return (
    <a
      href={href}
      target="_blank"
      rel="noopener noreferrer"
      className={`underline wrap-anywhere hover:text-accent-strong ${className}`}
    >
      {href}
    </a>
  )
}
