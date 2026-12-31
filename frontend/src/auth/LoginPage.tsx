import { Button } from '../components/Button'
import { useSession } from './SessionContext'

export function LoginPage({ returnTo = '/' }: { returnTo?: string }) {
  const { login, expired, loginFailed } = useSession()

  return (
    <main className="mx-auto flex min-h-dvh max-w-md flex-col justify-center px-4 py-10">
      <title>Entrar · Encurtador de URLs</title>
      <div className="rounded-lg border border-line bg-white p-6 sm:p-8">
        <h1 className="text-2xl font-semibold">Encurtador de URLs</h1>
        <p className="mt-2 text-muted">
          Crie links curtos e gerencie todos em um só lugar. Se ainda não tem conta, você pode criar uma na próxima
          página.
        </p>
        {loginFailed ? (
          <p role="alert" className="mt-4 rounded-md bg-danger-soft p-3 text-danger-strong">
            Não foi possível entrar. Tente de novo.
          </p>
        ) : (
          expired && (
            <p role="alert" className="mt-4 rounded-md bg-accent-soft p-3 text-accent-strong">
              Sua sessão terminou. Entre de novo para continuar.
            </p>
          )
        )}
        <Button className="mt-6 w-full" onClick={() => login(returnTo)}>
          Entrar
        </Button>
      </div>
    </main>
  )
}
