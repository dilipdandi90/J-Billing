import { useState } from 'react'
import { NavLink, Outlet, useNavigate } from 'react-router-dom'
import {
  LayoutDashboard, FilePlus2, ReceiptText, Users, Store, Settings, LogOut, Menu, X, Gem,
} from 'lucide-react'
import { useAuth } from '../context/AuthContext'
import { initials, money0 } from '../lib/format'
import { cx } from './ui'

const NAV = [
  { to: '/', label: 'Dashboard', icon: LayoutDashboard, end: true },
  { to: '/invoices/new', label: 'New Bill', icon: FilePlus2 },
  { to: '/invoices', label: 'Invoices', icon: ReceiptText, end: true },
  { to: '/customers', label: 'Customers', icon: Users },
  { to: '/profile', label: 'Shop Profile', icon: Store },
  { to: '/settings', label: 'Settings', icon: Settings },
]

export function Logo({ light = true, shopName }) {
  return (
    <div className="flex items-center gap-3">
      <div className="relative grid size-11 place-items-center rounded-2xl bg-gold-gradient shadow-[0_8px_24px_-6px_rgb(212_160_23/0.6)]">
        <Gem className="size-5 text-ink-950" strokeWidth={2.2} />
      </div>
      <div className="leading-tight">
        <div className={cx('font-brand text-2xl font-bold', light ? 'text-gold-gradient' : 'text-ink-950')}>J-Billing</div>
        <div className={cx('max-w-[150px] truncate text-[10px] font-semibold uppercase tracking-[0.2em]', light ? 'text-white/40' : 'text-ink-400')}>
          {shopName || 'Jewellery Suite'}
        </div>
      </div>
    </div>
  )
}

function Sidebar({ onNavigate }) {
  const { user, profile, settings, logout } = useAuth()
  const navigate = useNavigate()

  return (
    <div className="relative flex h-full flex-col overflow-hidden bg-ink-950 text-white">
      {/* decorative glow */}
      <div className="pointer-events-none absolute -top-24 -right-24 size-64 rounded-full bg-gold-500/20 blur-3xl" />
      <div className="pointer-events-none absolute bottom-10 -left-20 size-52 rounded-full bg-gold-600/10 blur-3xl" />

      <div className="relative px-6 pt-7 pb-6">
        <Logo shopName={profile?.shopName} />
      </div>

      <nav className="relative flex-1 space-y-1 overflow-y-auto px-4 scrollbar-thin">
        <p className="px-3 pb-2 text-[10px] font-bold uppercase tracking-[0.2em] text-white/30">Menu</p>
        {NAV.map(({ to, label, icon: Icon, end }) => (
          <NavLink
            key={to}
            to={to}
            end={end}
            onClick={onNavigate}
            className={({ isActive }) =>
              cx(
                'group relative flex items-center gap-3 rounded-xl px-3.5 py-3 text-sm font-medium transition-all duration-200',
                isActive
                  ? 'bg-gradient-to-r from-gold-500/20 to-gold-500/0 text-gold-200'
                  : 'text-white/55 hover:bg-white/5 hover:text-white',
              )
            }
          >
            {({ isActive }) => (
              <>
                {isActive && <span className="absolute inset-y-2 left-0 w-1 rounded-r-full bg-gold-gradient" />}
                <Icon className={cx('size-[18px] transition-transform group-hover:scale-110', isActive && 'text-gold-300')} />
                {label}
              </>
            )}
          </NavLink>
        ))}

        {settings && (
          <button
            onClick={() => { navigate('/settings#rates'); onNavigate?.() }}
            className="mt-6 block w-full rounded-2xl border border-gold-500/20 bg-gradient-to-br from-gold-500/15 to-transparent p-4 text-left transition hover:border-gold-500/40"
          >
            <div className="mb-2 flex items-center gap-1.5 text-[10px] font-bold uppercase tracking-[0.18em] text-gold-300/80">
              Today&apos;s Rate
            </div>
            <div className="flex items-baseline justify-between">
              <span className="text-xs text-white/50">Gold 22K</span>
              <span className="font-semibold text-gold-200">{money0(settings.gold22Rate)}<span className="text-[10px] text-white/40">/g</span></span>
            </div>
            <div className="mt-1 flex items-baseline justify-between">
              <span className="text-xs text-white/50">Silver</span>
              <span className="font-semibold text-white/80">{money0(settings.silverRate)}<span className="text-[10px] text-white/40">/g</span></span>
            </div>
          </button>
        )}
      </nav>

      <div className="relative m-4 flex items-center gap-3 rounded-2xl bg-white/5 p-3 ring-1 ring-white/10">
        <div className="grid size-10 shrink-0 place-items-center rounded-xl bg-gold-gradient text-sm font-bold text-ink-950">
          {initials(user?.ownerName)}
        </div>
        <div className="min-w-0 flex-1">
          <div className="truncate text-sm font-semibold">{user?.ownerName}</div>
          <div className="truncate text-xs text-white/40">{user?.mobile}</div>
        </div>
        <button
          title="Logout"
          onClick={() => { logout(); navigate('/login') }}
          className="grid size-9 place-items-center rounded-xl text-white/50 transition hover:bg-rose-500/20 hover:text-rose-300"
        >
          <LogOut className="size-4" />
        </button>
      </div>
    </div>
  )
}

export default function Layout() {
  const [open, setOpen] = useState(false)
  const { profile } = useAuth()

  return (
    <div className="min-h-screen">
      {/* Desktop sidebar */}
      <aside className="no-print fixed inset-y-0 left-0 z-30 hidden w-[272px] lg:block">
        <Sidebar />
      </aside>

      {/* Mobile top bar */}
      <header className="no-print sticky top-0 z-30 flex items-center justify-between border-b border-ink-100 bg-white/80 px-4 py-3 backdrop-blur-xl lg:hidden">
        <Logo light={false} shopName={profile?.shopName} />
        <button onClick={() => setOpen(true)} className="grid size-10 place-items-center rounded-xl bg-ink-950 text-gold-200">
          <Menu className="size-5" />
        </button>
      </header>

      {/* Mobile drawer */}
      {open && (
        <div className="no-print fixed inset-0 z-50 lg:hidden">
          <div className="absolute inset-0 bg-ink-950/60 backdrop-blur-sm" onClick={() => setOpen(false)} />
          <div className="animate-fade-up absolute inset-y-0 left-0 w-[280px]">
            <Sidebar onNavigate={() => setOpen(false)} />
            <button onClick={() => setOpen(false)} className="absolute top-6 -right-12 grid size-10 place-items-center rounded-xl bg-white text-ink-900">
              <X className="size-5" />
            </button>
          </div>
        </div>
      )}

      <main className="lg:pl-[272px]">
        <div className="mx-auto max-w-[1400px] px-4 py-6 sm:px-6 lg:px-10 lg:py-9">
          <Outlet />
        </div>
      </main>
    </div>
  )
}
