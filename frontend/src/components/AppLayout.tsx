import { Link, NavLink, Outlet, useLocation, useNavigate } from 'react-router'
import { useQuery } from '@tanstack/react-query'
import {
  Bell, History, Inbox, LayoutDashboard, LogOut, Plus, Search, Shield, Sparkles, SearchX,
} from 'lucide-react'
import { useEffect } from 'react'
import { Logo } from '@/components/Logo'
import { Avatar } from '@/components/States'
import { Button } from '@/components/ui/button'
import {
  DropdownMenu, DropdownMenuContent, DropdownMenuItem, DropdownMenuLabel, DropdownMenuSeparator, DropdownMenuTrigger,
} from '@/components/ui/dropdown-menu'
import { api } from '@/lib/api'
import { useAuth } from '@/lib/auth-context'
import { cn } from '@/lib/utils'

/** Unread notifications, polled every 30 s while the tab is visible (no websockets needed at campus scale). */
function useUnreadCount(enabled: boolean) {
  return useQuery({
    queryKey: ['notifications', 'unread-count'],
    queryFn: api.notifications.unreadCount,
    enabled,
    refetchInterval: 30_000,
    refetchIntervalInBackground: false,
    select: (d) => d.count,
  })
}

function useMetaConfig() {
  return useQuery({ queryKey: ['meta', 'config'], queryFn: api.meta.config, staleTime: Infinity })
}

const navLinkClass = ({ isActive }: { isActive: boolean }) =>
  cn(
    'rounded-lg px-3 py-2 text-sm font-medium transition-colors',
    isActive ? 'bg-secondary text-foreground' : 'text-muted-foreground hover:text-foreground',
  )

function ReportMenu() {
  return (
    <DropdownMenu>
      <DropdownMenuTrigger asChild>
        <Button size="sm" className="h-9"><Plus />Report item</Button>
      </DropdownMenuTrigger>
      <DropdownMenuContent align="end" className="w-64">
        <DropdownMenuItem asChild>
          <Link to="/report/lost" className="items-start">
            <SearchX className="mt-0.5" />
            <span><span className="block font-medium">I lost something</span><span className="text-xs text-muted-foreground">We'll look for matching found items</span></span>
          </Link>
        </DropdownMenuItem>
        <DropdownMenuItem asChild>
          <Link to="/report/found" className="items-start">
            <Sparkles className="mt-0.5" />
            <span><span className="block font-medium">I found something</span><span className="text-xs text-muted-foreground">Help it get back to its owner</span></span>
          </Link>
        </DropdownMenuItem>
      </DropdownMenuContent>
    </DropdownMenu>
  )
}

function UserMenu() {
  const { user, logout } = useAuth()
  const navigate = useNavigate()
  if (!user) return null
  return (
    <DropdownMenu>
      <DropdownMenuTrigger asChild>
        <button className="rounded-full focus-visible:outline-2" aria-label="Account menu">
          <Avatar name={user.displayName} className="size-9" />
        </button>
      </DropdownMenuTrigger>
      <DropdownMenuContent align="end" className="w-56">
        <DropdownMenuLabel>
          <span className="block text-sm font-medium text-foreground">{user.displayName}</span>
          <span className="block truncate">{user.email}</span>
        </DropdownMenuLabel>
        <DropdownMenuSeparator />
        <DropdownMenuItem asChild><Link to="/dashboard"><LayoutDashboard />Dashboard</Link></DropdownMenuItem>
        <DropdownMenuItem asChild><Link to="/inbox"><Inbox />Inbox</Link></DropdownMenuItem>
        <DropdownMenuItem asChild><Link to="/history"><History />Recovery history</Link></DropdownMenuItem>
        {user.role === 'ADMIN' && (
          <DropdownMenuItem asChild><Link to="/admin"><Shield />Moderation</Link></DropdownMenuItem>
        )}
        <DropdownMenuSeparator />
        <DropdownMenuItem
          onSelect={async () => {
            await logout()
            navigate('/')
          }}
        >
          <LogOut />Sign out
        </DropdownMenuItem>
      </DropdownMenuContent>
    </DropdownMenu>
  )
}

function Header() {
  const { user, loading } = useAuth()
  const unread = useUnreadCount(!!user)
  const count = unread.data ?? 0
  return (
    <header className="sticky top-0 z-40 border-b bg-background/85 backdrop-blur-md">
      <div className="mx-auto flex h-16 max-w-6xl items-center gap-2 px-4 sm:px-6">
        <Link to="/" className="mr-4 rounded-lg" aria-label="FindBack home">
          <Logo />
        </Link>
        <nav aria-label="Main" className="hidden items-center gap-1 md:flex">
          <NavLink to="/browse" className={navLinkClass}>Browse</NavLink>
          {user && <NavLink to="/dashboard" className={navLinkClass}>Dashboard</NavLink>}
          {user && <NavLink to="/inbox" className={navLinkClass}>Inbox</NavLink>}
          {user?.role === 'ADMIN' && <NavLink to="/admin" className={navLinkClass}>Moderation</NavLink>}
        </nav>
        <div className="ml-auto flex items-center gap-2">
          {loading ? null : user ? (
            <>
              <div className="hidden sm:block"><ReportMenu /></div>
              <Button variant="ghost" size="icon" asChild className="relative">
                <Link to="/inbox" aria-label={count > 0 ? `Notifications, ${count} unread` : 'Notifications'}>
                  <Bell className="size-5" />
                  {count > 0 && (
                    <span className="absolute top-1.5 right-1.5 flex min-w-4 items-center justify-center rounded-full bg-lost px-1 text-[10px] leading-4 font-semibold text-white">
                      {count > 9 ? '9+' : count}
                    </span>
                  )}
                </Link>
              </Button>
              <UserMenu />
            </>
          ) : (
            <>
              <Button variant="ghost" size="sm" className="h-9" asChild><Link to="/login">Sign in</Link></Button>
              <Button size="sm" className="h-9" asChild><Link to="/register">Join FindBack</Link></Button>
            </>
          )}
        </div>
      </div>
    </header>
  )
}

function MobileNav() {
  const { user } = useAuth()
  if (!user) return null
  const item = ({ isActive }: { isActive: boolean }) =>
    cn('flex flex-1 flex-col items-center gap-0.5 py-2 text-[11px] font-medium', isActive ? 'text-primary' : 'text-muted-foreground')
  return (
    <nav aria-label="Mobile" className="fixed inset-x-0 bottom-0 z-40 flex border-t bg-background/95 pb-[env(safe-area-inset-bottom)] backdrop-blur md:hidden">
      <NavLink to="/browse" className={item}><Search className="size-5" />Browse</NavLink>
      <NavLink to="/dashboard" className={item}><LayoutDashboard className="size-5" />Dashboard</NavLink>
      <NavLink to="/report" className={item}>
        <span className="-mt-5 flex size-11 items-center justify-center rounded-full bg-primary text-primary-foreground shadow-md"><Plus className="size-5" /></span>
        Report
      </NavLink>
      <NavLink to="/inbox" className={item}><Inbox className="size-5" />Inbox</NavLink>
      <NavLink to="/history" className={item}><History className="size-5" />History</NavLink>
    </nav>
  )
}

function DemoBanner() {
  const config = useMetaConfig()
  if (!config.data?.demoAccounts && !config.data?.demoReadOnly) return null
  return (
    <div className="bg-foreground px-4 py-2 text-center text-[13px] text-background">
      {config.data?.demoReadOnly
        ? 'Public demo: browsing and sign-in work, but changes are disabled. Run FindBack locally for the full workflow.'
        : 'Demo data loaded: everyone and everything here is fictional.'}{' '}
      {config.data?.demoAccounts && (
        <Link to="/demo" className="font-medium underline underline-offset-2">Take the guided tour</Link>
      )}
    </div>
  )
}

function Footer() {
  return (
    <footer className="mt-16 border-t pb-20 md:pb-0">
      <div className="mx-auto flex max-w-6xl flex-col gap-3 px-4 py-8 text-sm text-muted-foreground sm:flex-row sm:items-center sm:justify-between sm:px-6">
        <Logo className="opacity-80" />
        <p>A campus lost &amp; found built around privacy. Matching is explainable; returns are never automatic.</p>
      </div>
    </footer>
  )
}

export function AppLayout() {
  const { pathname } = useLocation()
  useEffect(() => {
    window.scrollTo(0, 0)
  }, [pathname])
  return (
    <div className="flex min-h-dvh flex-col">
      <a href="#main" className="sr-only focus:not-sr-only focus:absolute focus:top-2 focus:left-2 focus:z-50 focus:rounded-lg focus:bg-card focus:px-3 focus:py-2 focus:shadow">
        Skip to content
      </a>
      <DemoBanner />
      <Header />
      <main id="main" className="flex-1">
        <Outlet />
      </main>
      <Footer />
      <MobileNav />
    </div>
  )
}
