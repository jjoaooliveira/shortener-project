import { useQuery } from '@tanstack/react-query'
import { Link, NavLink, Outlet } from 'react-router'

import { customerQueryOptions } from '../api/customer'
import { useSession } from '../auth/SessionContext'
import { Button } from '../components/Button'

const navigation = [
  { to: '/', label: 'Links' },
  { to: '/profile', label: 'Perfil' },
]

export function AppLayout() {
  const { user, logout } = useSession()
  // The person can change the name in the profile, and the token would still have the old one.
  const { data: customer } = useQuery(customerQueryOptions)

  return (
    <>
      <a
        href="#content"
        className="sr-only focus:not-sr-only focus:absolute focus:z-10 focus:bg-white focus:p-3 focus:text-accent"
      >
        Ir para o conteúdo
      </a>
      <header className="border-b border-line bg-white">
        <div className="mx-auto flex max-w-5xl flex-wrap items-center gap-x-2 gap-y-1 sm:gap-x-6 px-4 py-2">
          <Link to="/" className="text-lg font-semibold text-accent">
            Encurtador
          </Link>
          <div className="ml-auto flex min-w-0 items-center gap-2 sm:order-last">
            <span className="max-w-24 truncate text-muted sm:max-w-60">{customer?.name || user?.name}</span>
            <Button variant="ghost" onClick={logout}>
              Sair
            </Button>
          </div>
          <nav aria-label="Principal" className="w-full sm:w-auto">
            <ul className="flex gap-1">
              {navigation.map(({ to, label }) => (
                <li key={to}>
                  <NavLink
                    to={to}
                    end
                    className="flex min-h-11 items-center border-b-2 border-transparent px-3 hover:text-accent aria-[current=page]:border-accent aria-[current=page]:font-medium aria-[current=page]:text-accent"
                  >
                    {label}
                  </NavLink>
                </li>
              ))}
            </ul>
          </nav>
        </div>
      </header>
      <main id="content" tabIndex={-1} className="mx-auto max-w-5xl px-4 py-6 outline-none sm:py-8">
        <Outlet />
      </main>
    </>
  )
}
