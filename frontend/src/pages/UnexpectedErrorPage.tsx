import { Button } from '../components/Button'

/** Shown when a page fails to render. */
export function UnexpectedErrorPage() {
  return (
    <main className="mx-auto flex min-h-dvh max-w-md flex-col justify-center px-4 py-10">
      <title>Erro · Encurtador de URLs</title>
      <h1 className="text-2xl font-semibold">Algo deu errado</h1>
      <p className="mt-2 text-muted">Não foi possível mostrar esta página. Recarregue para tentar de novo.</p>
      <Button className="mt-6 self-start" onClick={() => window.location.reload()}>
        Recarregar
      </Button>
    </main>
  )
}
