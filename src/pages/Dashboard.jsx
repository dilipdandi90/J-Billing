import { useCallback, useEffect, useRef, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import {
  ArrowUpRight, CalendarDays, Coins, FilePlus2, IndianRupee, Pencil, ReceiptText, RefreshCw, TrendingUp, Users, Wallet, AlertCircle,
} from 'lucide-react'
import { api } from '../lib/api'
import { deriveGoldRates, fetchLiveMarketDirect, formatCountdown } from '../lib/calc'
import { fmtDate, fmtDateTime, money, money0, num } from '../lib/format'
import { useAuth } from '../context/AuthContext'
import { useToast } from '../context/ToastContext'
import { Badge, Button, Card, EmptyState, Input, Modal, PageLoader, SectionTitle, Segmented, Toggle } from '../components/ui'

function greeting() {
  const h = new Date().getHours()
  return h < 12 ? 'Good morning' : h < 17 ? 'Good afternoon' : 'Good evening'
}

function Stat({ icon: Icon, label, value, sub, dark, delay = 0 }) {
  return (
    <div
      style={{ animationDelay: `${delay}ms` }}
      className={
        'animate-fade-up group relative overflow-hidden rounded-3xl p-5 transition-all duration-300 hover:-translate-y-1 ' +
        (dark
          ? 'bg-ink-950 text-white shadow-[0_20px_50px_-20px_rgb(16_14_10/0.9)]'
          : 'card hover:shadow-[0_20px_50px_-20px_rgb(80_60_20/0.25)]')
      }
    >
      {dark && <div className="pointer-events-none absolute -top-16 -right-16 size-44 rounded-full bg-gold-500/30 blur-3xl" />}
      <div className="relative flex items-start justify-between">
        <span className={'grid size-11 place-items-center rounded-2xl ' + (dark ? 'bg-gold-gradient text-ink-950' : 'bg-gold-50 text-gold-700 ring-1 ring-gold-200/70')}>
          <Icon className="size-5" />
        </span>
        <ArrowUpRight className={'size-4 transition-transform group-hover:translate-x-0.5 group-hover:-translate-y-0.5 ' + (dark ? 'text-gold-300/60' : 'text-ink-300')} />
      </div>
      <div className={'relative mt-5 text-xs font-semibold uppercase tracking-[0.12em] ' + (dark ? 'text-white/50' : 'text-ink-400')}>{label}</div>
      <div className={'relative mt-1 text-[28px] leading-tight font-bold tracking-tight ' + (dark ? 'text-gold-gradient' : 'text-ink-950')}>{value}</div>
      {sub && <div className={'relative mt-1 text-xs ' + (dark ? 'text-white/40' : 'text-ink-400')}>{sub}</div>}
    </div>
  )
}

function SalesChart({ data }) {
  const max = Math.max(...data.map((d) => num(d.total)), 1)
  return (
    <div className="flex h-56 items-end gap-2 sm:gap-4">
      {data.map((d, i) => {
        const h = (num(d.total) / max) * 100
        const isToday = i === data.length - 1
        return (
          <div key={d.date} className="group flex h-full flex-1 flex-col items-center justify-end gap-2">
            <div className="relative flex w-full flex-1 items-end justify-center">
              <div className="pointer-events-none absolute -top-1 z-10 -translate-y-full rounded-lg bg-ink-950 px-2 py-1 text-[11px] font-semibold whitespace-nowrap text-gold-200 opacity-0 transition group-hover:opacity-100">
                {money0(d.total)}
              </div>
              <div
                style={{ height: `${Math.max(h, 3)}%`, transitionDelay: `${i * 60}ms` }}
                className={
                  'w-full max-w-12 rounded-t-xl rounded-b-md transition-all duration-700 ' +
                  (isToday ? 'bg-gold-gradient shadow-[0_8px_24px_-6px_rgb(212_160_23/0.6)]' : 'bg-gradient-to-t from-ink-200 to-ink-100 group-hover:from-gold-300 group-hover:to-gold-100')
                }
              />
            </div>
            <span className={'text-[11px] font-semibold ' + (isToday ? 'text-gold-700' : 'text-ink-400')}>
              {new Date(d.date + 'T00:00:00').toLocaleDateString('en-IN', { weekday: 'short' })}
            </span>
          </div>
        )
      })}
    </div>
  )
}

/** Mounted only while open, so the form starts from the latest rates each time. */
function RatesModal({ onClose, live, onSynced }) {
  const open = true
  const { settings, setSettings } = useAuth()
  const toast = useToast()
  const [form, setForm] = useState(() => ({
    gold24Rate: settings?.gold24Rate, gold22Rate: settings?.gold22Rate, gold18Rate: settings?.gold18Rate,
    gold14Rate: settings?.gold14Rate, silverRate: settings?.silverRate, platinumRate: settings?.platinumRate,
    autoSyncRates: settings?.autoSyncRates !== false,
    rateUpdateIntervalMinutes: String(settings?.rateUpdateIntervalMinutes ?? 60),
    marketPremiumPercent: settings?.marketPremiumPercent ?? 17,
  }))
  const [autoCalc, setAutoCalc] = useState(true)
  const [syncing, setSyncing] = useState(false)
  const [saving, setSaving] = useState(false)

  const changeField = (k, val) => {
    if (k === 'gold24Rate' && autoCalc) {
      const d = deriveGoldRates(val)
      setForm((p) => ({
        ...p,
        gold24Rate: val,
        gold22Rate: val === '' ? '' : d.gold22Rate,
        gold18Rate: val === '' ? '' : d.gold18Rate,
        gold14Rate: val === '' ? '' : d.gold14Rate,
      }))
      return
    }
    setForm((p) => ({ ...p, [k]: val }))
  }

  const toggleAutoCalc = (on) => {
    setAutoCalc(on)
    if (on && num(form.gold24Rate) > 0) {
      const d = deriveGoldRates(form.gold24Rate)
      setForm((p) => ({ ...p, ...d }))
    }
  }

  const syncNow = async () => {
    setSyncing(true)
    try {
      const res = await api.post('/rates/sync-now', {})
      onSynced?.(res)
      if (res?.settings) {
        setSettings(res.settings)
        setForm((p) => ({
          ...p,
          gold24Rate: res.settings.gold24Rate,
          gold22Rate: res.settings.gold22Rate,
          gold18Rate: res.settings.gold18Rate,
          gold14Rate: res.settings.gold14Rate,
          silverRate: res.settings.silverRate,
        }))
      }
      toast.success('Live market rates applied')
    } catch (e) {
      toast.error(e.message)
    } finally {
      setSyncing(false)
    }
  }

  const save = async () => {
    setSaving(true)
    try {
      const body = {
        gold24Rate: num(form.gold24Rate),
        gold22Rate: num(form.gold22Rate),
        gold18Rate: num(form.gold18Rate),
        gold14Rate: num(form.gold14Rate),
        silverRate: num(form.silverRate),
        platinumRate: num(form.platinumRate),
        autoCalculateGold: autoCalc,
        autoSyncRates: !!form.autoSyncRates,
        rateUpdateIntervalMinutes: Math.max(1, num(form.rateUpdateIntervalMinutes) || 60),
        marketPremiumPercent: num(form.marketPremiumPercent),
      }
      const s = await api.patch('/settings/rates', body)
      setSettings(s)
      onSynced?.()
      toast.success("Today's rates updated")
      onClose()
    } catch (e) {
      toast.error(e.message)
    } finally {
      setSaving(false)
    }
  }

  const fields = [
    ['gold24Rate', 'Gold 24K'], ['gold22Rate', 'Gold 22K'], ['gold18Rate', 'Gold 18K'],
    ['gold14Rate', 'Gold 14K'], ['silverRate', 'Silver (999)'], ['platinumRate', 'Platinum'],
  ]
  return (
    <Modal open={open} onClose={onClose} title="Update Today's Rates"
      footer={<><Button variant="ghost" onClick={onClose}>Cancel</Button><Button loading={saving} onClick={save}>Save Rates</Button></>}>
      {live?.market?.gold24Rate && (
        <div className="mb-4 flex items-center justify-between gap-3 rounded-2xl border border-gold-200 bg-gold-50 p-3.5">
          <div>
            <div className="text-sm font-bold text-ink-900">Actual Live 24K: {money0(live.market.gold24Rate)}/g</div>
            <div className="text-xs text-ink-500">
              22K {money0(live.market.gold22Rate)} · 18K {money0(live.market.gold18Rate)} · Refreshes every 1m
            </div>
          </div>
          <Button size="sm" icon={RefreshCw} loading={syncing} onClick={syncNow}>Use Live</Button>
        </div>
      )}
      <div className="mb-4">
        <Toggle checked={autoCalc} onChange={toggleAutoCalc} label="Auto-calculate 22K / 18K / 14K from 24K" description="Entering 24K rate updates 22K (916), 18K & 14K automatically" />
      </div>
      <div className="grid grid-cols-2 gap-4">
        {fields.map(([k, l]) => (
          <Input key={k} label={l} type="number" step="0.01" prefix="₹" suffix="/g" value={form[k] ?? ''} onChange={(e) => changeField(k, e.target.value)} />
        ))}
      </div>
      <div className="mt-4 space-y-3 border-t border-ink-100 pt-4">
        <Toggle checked={!!form.autoSyncRates} onChange={(v) => setForm((p) => ({ ...p, autoSyncRates: v }))} label="Auto-update shop rates from live market" description="Market refreshes every 1 min · shop updates on schedule" />
        {form.autoSyncRates && (
          <div className="grid gap-3 sm:grid-cols-2">
            <div>
              <span className="field-label">Update schedule</span>
              <Segmented className="w-full" value={String(form.rateUpdateIntervalMinutes || '60')} onChange={(v) => setForm((p) => ({ ...p, rateUpdateIntervalMinutes: v }))}
                options={[{ value: '60', label: 'Every 1 hr' }, { value: '15', label: '15 min' }, { value: '1', label: '1 min' }]} />
            </div>
            <Input label="Local spread / duty (%)" type="number" step="0.1" suffix="%" value={form.marketPremiumPercent ?? 0} onChange={(e) => setForm((p) => ({ ...p, marketPremiumPercent: e.target.value }))} />
          </div>
        )}
      </div>
    </Modal>
  )
}

export default function Dashboard() {
  const { user, profile, settings, setSettings, profileComplete } = useAuth()
  const settingsRef = useRef(settings)
  useEffect(() => { settingsRef.current = settings }, [settings])
  const toast = useToast()
  const navigate = useNavigate()
  const [data, setData] = useState(null)
  const [live, setLive] = useState(null)
  const [syncing, setSyncing] = useState(false)
  const [error, setError] = useState('')
  const [ratesOpen, setRatesOpen] = useState(false)

  const applyDirectMarket = useCallback(async (forceApply = false) => {
    const cur = settingsRef.current
    const market = await fetchLiveMarketDirect(cur?.marketPremiumPercent ?? 17)
    const intervalMin = Math.max(1, num(cur?.rateUpdateIntervalMinutes) || 60)
    const autoSync = cur?.autoSyncRates !== false
    const isDefault7k = num(cur?.gold24Rate) === 7800 && num(cur?.gold22Rate) === 7150
    const updatedMs = cur?.ratesUpdatedAt ? new Date(cur.ratesUpdatedAt).getTime() : 0
    const due = forceApply || (autoSync && (isDefault7k || !updatedMs || Date.now() - updatedMs >= intervalMin * 60_000))

    let activeSettings = cur
    if (due) {
      const patch = {
        gold24Rate: market.gold24Rate,
        gold22Rate: market.gold22Rate,
        gold18Rate: market.gold18Rate,
        gold14Rate: market.gold14Rate,
        ...(market.silverRate ? { silverRate: market.silverRate } : {}),
      }
      try {
        activeSettings = await api.patch('/settings/rates', patch)
        setSettings(activeSettings)
      } catch { /* ignore */ }
    }
    const baseMs = activeSettings?.ratesUpdatedAt ? new Date(activeSettings.ratesUpdatedAt).getTime() : Date.now()
    const secLeft = autoSync ? Math.max(0, Math.round((baseMs + intervalMin * 60_000 - Date.now()) / 1000)) : 0
    const overview = {
      market,
      shop: { ...activeSettings, autoSyncRates: autoSync, secondsUntilNextUpdate: secLeft },
      settings: activeSettings,
    }
    setLive(overview)
    return overview
  }, [setSettings])

  const loadLive = useCallback(async () => {
    try {
      const res = await api.get('/rates/live')
      if (res?.market?.gold24Rate) {
        setLive(res)
        if (res?.settings) setSettings(res.settings)
        return
      }
    } catch { /* fallback to direct market feed */ }
    try { await applyDirectMarket(false) } catch { /* ignore */ }
  }, [applyDirectMarket, setSettings])

  useEffect(() => {
    let alive = true
    api.get('/dashboard').then((d) => { if (alive) setData(d) }).catch((e) => { if (alive) setError(e.message) })
    const refreshLive = () => {
      api.get('/rates/live').then((res) => {
        if (!alive) return
        if (res?.market?.gold24Rate) {
          setLive(res)
          if (res?.settings) setSettings(res.settings)
          return
        }
        applyDirectMarket(false).catch(() => {})
      }).catch(() => {
        if (alive) applyDirectMarket(false).catch(() => {})
      })
    }
    refreshLive()
    const id = setInterval(refreshLive, 60_000)
    return () => { alive = false; clearInterval(id) }
  }, [applyDirectMarket, setSettings])

  const syncNow = async () => {
    setSyncing(true)
    try {
      let res
      try {
        res = await api.post('/rates/sync-now', {})
        setLive(res)
        if (res?.settings) setSettings(res.settings)
      } catch {
        res = await applyDirectMarket(true)
      }
      toast.success('Shop rates synced with live market')
    } catch (e) {
      toast.error(e.message)
    } finally {
      setSyncing(false)
    }
  }

  if (error) return <EmptyState icon={AlertCircle} title="Couldn't load dashboard" text={error} />
  if (!data) return <PageLoader />

  const rates = settings
    ? [
        ['24K Gold', settings.gold24Rate], ['22K Gold', settings.gold22Rate], ['18K Gold', settings.gold18Rate],
        ['Silver', settings.silverRate], ['Platinum', settings.platinumRate],
      ]
    : []

  return (
    <div>
      {/* Hero */}
      <div className="animate-fade-up relative mb-7 overflow-hidden rounded-[2rem] bg-ink-950 p-7 text-white sm:p-9">
        <div className="pointer-events-none absolute -top-32 right-0 size-96 rounded-full bg-gold-500/25 blur-3xl" />
        <div className="pointer-events-none absolute -bottom-24 left-1/3 size-72 rounded-full bg-gold-700/20 blur-3xl" />
        <div className="relative flex flex-col gap-6 lg:flex-row lg:items-center lg:justify-between">
          <div>
            <p className="flex items-center gap-2 text-sm text-white/50">
              <CalendarDays className="size-4" /> {fmtDate(new Date())}
            </p>
            <h1 className="mt-2 font-display text-4xl font-semibold sm:text-5xl">
              {greeting()}, <span className="text-gold-gradient italic">{user?.ownerName?.split(' ')[0]}</span>
            </h1>
            <p className="mt-2 text-white/50">{profile?.shopName ? `Here's how ${profile.shopName} is doing today.` : 'Welcome to your billing dashboard.'}</p>
          </div>
          <div className="flex flex-wrap gap-3">
            <Button size="lg" icon={FilePlus2} onClick={() => navigate('/invoices/new')}>Create New Bill</Button>
            <Button size="lg" variant="outline" className="!border-white/15 !bg-white/5 !text-white hover:!bg-white/10" icon={Coins} onClick={() => setRatesOpen(true)}>
              Update Rates
            </Button>
          </div>
        </div>

        {/* rate ticker */}
        <div className="relative mt-8 grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-5">
          {rates.map(([l, v]) => (
            <div key={l} className="rounded-2xl border border-white/10 bg-white/5 px-4 py-3 backdrop-blur">
              <div className="text-[11px] font-semibold uppercase tracking-wider text-white/40">{l}</div>
              <div className="mt-0.5 text-lg font-bold text-gold-200">{money0(v)}<span className="text-xs font-medium text-white/40"> /g</span></div>
            </div>
          ))}
        </div>
        <div className="relative mt-3 flex flex-wrap items-center justify-between gap-3">
          {settings?.ratesUpdatedAt && <p className="text-xs text-white/40">Rates updated {fmtDateTime(settings.ratesUpdatedAt)}</p>}
          {live?.market?.gold24Rate && (
            <div className="flex flex-wrap items-center gap-3 rounded-xl border border-gold-500/25 bg-white/5 px-3 py-1.5 text-xs">
              <span className="inline-block size-2 rounded-full bg-emerald-400" />
              <span className="text-white/80">
                Actual live 24K: <b className="text-gold-200">{money0(live.market.gold24Rate)}/g</b>
              </span>
              <span className="text-white/45">
                · Refreshes every 1m{live.shop?.autoSyncRates ? ` · Next shop update in ${formatCountdown(live.shop.secondsUntilNextUpdate)}` : ' · Auto-sync off'}
              </span>
              <button type="button" onClick={syncNow} disabled={syncing} className="font-semibold text-gold-300 hover:underline disabled:opacity-50">
                {syncing ? 'Syncing…' : 'Sync now'}
              </button>
            </div>
          )}
        </div>
      </div>

      {!profileComplete && (
        <Link to="/profile?setup=1" className="animate-fade-up mb-7 flex items-center gap-4 rounded-2xl border border-gold-300 bg-gold-50 p-4 transition hover:bg-gold-100">
          <AlertCircle className="size-6 shrink-0 text-gold-700" />
          <div className="flex-1">
            <div className="font-semibold text-ink-900">Complete your shop profile</div>
            <div className="text-sm text-ink-500">Add shop name, address and GSTIN so they appear on every bill.</div>
          </div>
          <Pencil className="size-4 text-gold-700" />
        </Link>
      )}

      {/* Stats */}
      <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
        <Stat dark icon={IndianRupee} label="Today's Sales" value={money0(data.todaySales)} sub={`${data.todayCount} bill${data.todayCount === 1 ? '' : 's'} today`} />
        <Stat icon={TrendingUp} label="This Month" value={money0(data.monthSales)} sub={`${data.monthCount} bills · GST ${money0(data.monthGst)}`} delay={60} />
        <Stat icon={Coins} label="Metal Sold (Month)" value={`${num(data.monthGoldWeight).toFixed(2)} g`} sub={`Gold · Silver ${num(data.monthSilverWeight).toFixed(2)} g`} delay={120} />
        <Stat icon={Wallet} label="Outstanding" value={money0(data.outstanding)} sub={`${data.totalCustomers} customers · ${data.totalInvoices} invoices`} delay={180} />
      </div>

      <div className="mt-6 grid gap-6 xl:grid-cols-[1.4fr_1fr]">
        <Card className="p-6">
          <SectionTitle icon={TrendingUp} title="Sales — Last 7 Days" subtitle="Hover a bar for the day's total" />
          <SalesChart data={data.last7Days} />
        </Card>

        <Card className="p-6">
          <SectionTitle
            icon={ReceiptText}
            title="Recent Bills"
            action={<Link to="/invoices" className="text-xs font-semibold text-gold-700 hover:underline">View all</Link>}
          />
          {data.recent.length === 0 ? (
            <EmptyState icon={ReceiptText} title="No bills yet" text="Your latest invoices will show up here." action={<Button size="sm" icon={FilePlus2} onClick={() => navigate('/invoices/new')}>Create first bill</Button>} />
          ) : (
            <div className="-mx-2 space-y-1">
              {data.recent.map((r) => (
                <Link key={r.id} to={`/invoices/${r.id}`} className="flex items-center gap-3 rounded-2xl px-2 py-2.5 transition hover:bg-gold-50/70">
                  <div className="grid size-10 place-items-center rounded-xl bg-ink-50 text-ink-500 ring-1 ring-ink-100">
                    <Users className="size-4" />
                  </div>
                  <div className="min-w-0 flex-1">
                    <div className="truncate text-sm font-semibold text-ink-900">{r.customerName}</div>
                    <div className="text-xs text-ink-400">{r.invoiceNumber} · {fmtDate(r.invoiceDate)}</div>
                  </div>
                  <div className="text-right">
                    <div className="text-sm font-bold text-ink-900">{money(r.grandTotal)}</div>
                    <Badge tone={r.status}>{r.status}</Badge>
                  </div>
                </Link>
              ))}
            </div>
          )}
        </Card>
      </div>

      {ratesOpen && <RatesModal onClose={() => setRatesOpen(false)} live={live} onSynced={loadLive} />}
    </div>
  )
}
