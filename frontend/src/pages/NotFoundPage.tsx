import { Link } from 'react-router'

export function NotFoundPage() {
  return (
    <main className="mx-auto flex min-h-dvh max-w-md flex-col justify-center px-4 py-10">
      <title>Página não encontrada · Encurtador de URLs</title>
      <h1 className="text-2xl font-semibold">Página não encontrada</h1>
      <p className="mt-2 text-muted">O endereço pode estar errado ou a página não existe mais.</p>
      <Link to="/" className="mt-6 self-start py-2 font-medium text-accent underline">
        Ir para seus links
      </Link>
    </main>
  )
}
