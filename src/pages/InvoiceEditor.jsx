import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import {
  ArrowLeftRight, CalendarDays, Gem, Plus, Printer, Receipt, Save, Search, UserRound, Wallet,
} from 'lucide-react'
import { api } from '../lib/api'
import { calcBill, defaultPurity, getItemTypes, isEmptyItem, METALS, purityOptions, rateFor } from '../lib/calc'
import { grams, money, num, todayISO } from '../lib/format'
import { useAuth } from '../context/AuthContext'
import { useToast } from '../context/ToastContext'
import ItemCard from '../components/ItemCard'
import { Button, Card, Input, PageHeader, PageLoader, SectionTitle, Select, Textarea, Toggle, cx } from '../components/ui'

const PAYMENT_MODES = ['CASH', 'UPI', 'CARD', 'BANK', 'MIXED']
let uid = 0
const key = () => `k${++uid}`

function newItem(settings, metal = 'GOLD', description = '') {
  const purity = defaultPurity(settings, metal)
  return {
    _k: key(),
    description,
    metal,
    purity,
    huid: '',
    pieces: 1,
    grossWeight: '',
    stoneWeight: '',
    rate: rateFor(settings, metal, purity),
    makingType: settings?.defaultMakingType || 'PERCENT',
    makingValue: num(metal === 'SILVER' ? settings?.defaultSilverMaking : settings?.defaultGoldMaking),
    stoneCharges: '',
    hallmarkCharges: metal === 'GOLD' ? num(settings?.defaultHallmarkCharge) : '',
  }
}

function newExchange(settings) {
  return { _k: key(), description: 'Old Gold', metal: 'GOLD', purity: '22K', weight: '', deductionPercent: 2, rate: rateFor(settings, 'GOLD', '22K') }
}

/* ------------------------------------------------------------ Customer box */
function CustomerBox({ customer, setCustomer }) {
  const [results, setResults] = useState([])
  const [open, setOpen] = useState(false)
  const timer = useRef()

  const search = (q) => {
    clearTimeout(timer.current)
    if (!q || q.length < 2) return setResults([])
    timer.current = setTimeout(() => {
      api.get('/customers', { q }).then((r) => { setResults(r.slice(0, 6)); setOpen(true) }).catch(() => {})
    }, 250)
  }

  const update = (k, v) => {
    const next = { ...customer, [k]: v }
    if (k === 'name' || k === 'mobile') { next.id = null; search(v) }
    setCustomer(next)
  }

  return (
    <Card className="relative z-20 p-6">
      <SectionTitle icon={UserRound} title="Customer" subtitle="Type a name or mobile to find an existing customer" />
      <div className="relative grid gap-4 sm:grid-cols-2">
        <Input label="Customer Name" placeholder="Walk-in Customer" value={customer.name} onChange={(e) => update('name', e.target.value)} onBlur={() => setTimeout(() => setOpen(false), 200)} prefix={<Search className="size-4" />} />
        <Input label="Mobile" placeholder="98XXXXXXXX" inputMode="numeric" maxLength={10} value={customer.mobile} onChange={(e) => update('mobile', e.target.value.replace(/\D/g, ''))} onBlur={() => setTimeout(() => setOpen(false), 200)} />
        <Input label="Address" placeholder="City / Area" value={customer.address} onChange={(e) => setCustomer({ ...customer, address: e.target.value })} />
        <Input label="Customer GSTIN (optional)" placeholder="For B2B bills" value={customer.gstin} onChange={(e) => setCustomer({ ...customer, gstin: e.target.value.toUpperCase() })} />

        {open && results.length > 0 && (
          <div className="animate-fade-up absolute top-[76px] left-0 z-30 w-full overflow-hidden rounded-2xl border border-ink-100 bg-white shadow-2xl sm:w-[calc(100%)]">
            {results.map((c) => (
              <button
                key={c.id}
                type="button"
                onMouseDown={() => { setCustomer({ id: c.id, name: c.name, mobile: c.mobile || '', address: c.address || '', gstin: c.gstin || '' }); setOpen(false) }}
                className="flex w-full items-center gap-3 px-4 py-3 text-left transition hover:bg-gold-50"
              >
                <span className="grid size-9 place-items-center rounded-xl bg-gold-gradient text-xs font-bold text-ink-950">{c.name[0]?.toUpperCase()}</span>
                <span className="flex-1">
                  <span className="block text-sm font-semibold">{c.name}</span>
                  <span className="block text-xs text-ink-400">{c.mobile} {c.address && `· ${c.address}`}</span>
                </span>
              </button>
            ))}
          </div>
        )}
      </div>
      {customer.id && <p className="mt-3 text-xs font-medium text-emerald-600">✓ Existing customer selected</p>}
    </Card>
  )
}

/* ------------------------------------------------------------ Page */
export default function InvoiceEditor() {
  const { id } = useParams()
  const editing = Boolean(id)
  const navigate = useNavigate()
  const toast = useToast()
  const { settings, setSettings } = useAuth()

  const [loading, setLoading] = useState(editing)
  const [saving, setSaving] = useState(false)
  const [invoiceNumber, setInvoiceNumber] = useState('')
  const [invoiceDate, setInvoiceDate] = useState(todayISO())
  const [customer, setCustomer] = useState({ id: null, name: '', mobile: '', address: '', gstin: '' })
  const [items, setItems] = useState(() => [newItem(settings)])
  const [exchangeOn, setExchangeOn] = useState(false)
  const [exchange, setExchange] = useState([])
  const [discount, setDiscount] = useState('')
  const [gstType, setGstType] = useState(settings?.defaultGstType || 'CGST_SGST')
  const [paymentMode, setPaymentMode] = useState('CASH')
  const [amountPaid, setAmountPaid] = useState('')
  const [paidTouched, setPaidTouched] = useState(false)
  const [notes, setNotes] = useState('')

  // Load existing invoice in edit mode
  useEffect(() => {
    if (!editing) return
    api.get(`/invoices/${id}`)
      .then((inv) => {
        setInvoiceNumber(inv.invoiceNumber)
        setInvoiceDate(inv.invoiceDate)
        setCustomer({ id: inv.customerId, name: inv.customerName === 'Walk-in Customer' ? '' : inv.customerName || '', mobile: inv.customerMobile || '', address: inv.customerAddress || '', gstin: inv.customerGstin || '' })
        setItems(inv.items.map((it) => ({ ...it, _k: key(), stoneWeight: num(it.stoneWeight) || '', stoneCharges: num(it.stoneCharges) || '', hallmarkCharges: num(it.hallmarkCharges) || '' })))
        setExchange(inv.exchangeItems.map((e) => ({ ...e, _k: key() })))
        setExchangeOn(inv.exchangeItems.length > 0)
        setDiscount(num(inv.discount) || '')
        setGstType(inv.gstType === 'NONE' ? settings?.defaultGstType || 'CGST_SGST' : inv.gstType)
        setPaymentMode(inv.paymentMode || 'CASH')
        setAmountPaid(inv.amountPaid)
        setPaidTouched(true)
        setNotes(inv.notes || '')
      })
      .catch((e) => { toast.error(e.message); navigate('/invoices') })
      .finally(() => setLoading(false))
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [id])

  const bill = useMemo(
    () => calcBill({ items, exchangeItems: exchangeOn ? exchange : [], discount, gstType, settings }),
    [items, exchange, exchangeOn, discount, gstType, settings],
  )

  const paid = paidTouched ? num(amountPaid) : bill.grandTotal
  const balance = Math.max(bill.grandTotal - paid, 0)

  const updateItem = (k, next) => setItems((list) => list.map((it) => (it._k === k ? next : it)))
  const addItem = (desc = '') => setItems((list) => [...list, newItem(settings, 'GOLD', desc)])

  const itemTypes = getItemTypes(settings)
  /** Owner adds a custom item type (e.g. "Kada") — saved to their shop for future bills. */
  const addItemType = async (name) => {
    if (itemTypes.some((t) => t.toLowerCase() === name.toLowerCase())) return
    try {
      const saved = await api.patch('/settings/lists', { itemTypes: [...itemTypes, name].join(',') })
      setSettings(saved)
      toast.success(`"${name}" added to your item list`)
    } catch (e) {
      toast.error(e.message)
    }
  }

  /** Owner adds a custom silver purity (e.g. 950) — saved for future bills. */
  const addSilverPurity = async (p) => {
    const list = purityOptions(settings, 'SILVER')
    if (list.includes(p)) return
    try {
      const saved = await api.patch('/settings/lists', { silverPurities: [...list, p].join(',') })
      setSettings(saved)
      toast.success(`Silver purity ${p} added`)
    } catch (e) {
      toast.error(e.message)
    }
  }

  const totalNet = bill.rows.reduce((a, r) => a + r.net, 0)

  const save = useCallback(async (thenPrint = false) => {
    const valid = items.filter((it) => !isEmptyItem(it))
    if (valid.length === 0) return toast.error('Add at least one item with weight')
    if (bill.grandTotal < 0) return toast.error('Exchange value is more than the bill total')

    const payload = {
      customer: customer.name.trim() ? { ...customer, name: customer.name.trim() } : null,
      invoiceDate,
      items: valid.map((it) => ({
        description: it.description || `${it.purity} ${METALS.find((m) => m.value === it.metal)?.label} Item`,
        metal: it.metal, purity: it.purity, huid: it.huid, pieces: it.stockUnitId ? 1 : (num(it.pieces) || 1),
        grossWeight: num(it.grossWeight), stoneWeight: num(it.stoneWeight), netWeight: bill.rows[items.indexOf(it)]?.net ?? 0,
        rate: num(it.rate), makingType: it.makingType, makingValue: num(it.makingValue),
        stoneCharges: num(it.stoneCharges), hallmarkCharges: num(it.hallmarkCharges),
        stockItemId: it.stockItemId || null, stockUnitId: it.stockUnitId || null, serialNumber: it.serialNumber || null,
      })),
      exchangeItems: exchangeOn ? exchange.filter((e) => num(e.weight) > 0).map((e) => ({ ...e, weight: num(e.weight), rate: num(e.rate), deductionPercent: num(e.deductionPercent) })) : [],
      discount: num(discount),
      gstType,
      paymentMode,
      amountPaid: paid,
      notes,
    }
    setSaving(true)
    try {
      const inv = editing ? await api.put(`/invoices/${id}`, payload) : await api.post('/invoices', payload)
      toast.success(editing ? 'Invoice updated' : `Invoice ${inv.invoiceNumber} created`)
      if (!editing) api.get('/settings').then(setSettings).catch(() => {}) // keep "next invoice number" in sync
      navigate(`/invoices/${inv.id}${thenPrint ? '?print=1' : ''}`)
    } catch (e) {
      toast.error(e.message)
    } finally {
      setSaving(false)
    }
  }, [items, bill, customer, invoiceDate, exchangeOn, exchange, discount, gstType, paymentMode, paid, notes, editing, id, navigate, toast, setSettings])

  // Ctrl/Cmd + S to save
  useEffect(() => {
    const onKey = (e) => {
      if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 's') { e.preventDefault(); save(false) }
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [save])

  if (loading || !settings) return <PageLoader />

  const sym = settings.currencySymbol || '₹'

  return (
    <div>
      <PageHeader
        title={editing ? `Edit ${invoiceNumber}` : 'New Bill'}
        subtitle={editing ? 'Update items, payment or customer details.' : 'Rates, making charges & GST are filled automatically from Settings.'}
        actions={<span className="hidden rounded-xl bg-white/80 px-3 py-2 text-xs text-ink-400 ring-1 ring-ink-100 sm:inline">Tip: press <kbd className="rounded bg-ink-100 px-1.5 py-0.5 font-semibold text-ink-700">Ctrl + S</kbd> to save</span>}
      />

      <div className="grid gap-6 xl:grid-cols-[1fr_380px]">
        {/* ---------------- Left ---------------- */}
        <div className="min-w-0 space-y-6">
          <CustomerBox customer={customer} setCustomer={setCustomer} />

          <Card className="p-6">
            <SectionTitle
              icon={Gem}
              title="Items"
              subtitle={`${items.length} item${items.length > 1 ? 's' : ''} · Net ${grams(totalNet)}`}
              action={<Button size="sm" variant="dark" icon={Plus} onClick={() => addItem()}>Add Item</Button>}
            />
            <div className="space-y-5">
              {items.map((it, i) => (
                <ItemCard
                  key={it._k}
                  item={it}
                  index={i}
                  calc={bill.rows[i]}
                  settings={settings}
                  itemTypes={itemTypes}
                  onAddType={addItemType}
                  onAddPurity={addSilverPurity}
                  canRemove={items.length > 1}
                  onChange={(next) => updateItem(it._k, next)}
                  onRemove={() => setItems((l) => l.filter((x) => x._k !== it._k))}
                  onDuplicate={() => setItems((l) => { const c = [...l]; c.splice(i + 1, 0, { ...it, _k: key(), huid: '' }); return c })}
                />
              ))}
            </div>
            <button type="button" onClick={() => addItem()}
              className="mt-5 flex w-full items-center justify-center gap-2 rounded-2xl border-2 border-dashed border-ink-200 py-4 text-[15px] font-semibold text-ink-500 transition hover:border-gold-400 hover:bg-gold-50 hover:text-gold-800">
              <Plus className="size-5" /> Add another item
            </button>
          </Card>

          {settings.enableOldGoldExchange && (
            <Card className="p-6">
              <SectionTitle icon={ArrowLeftRight} title="Old Gold / Silver Exchange" subtitle="Value is deducted from the bill total after GST"
                action={<div className="w-28 shrink-0 sm:w-40"><Toggle checked={exchangeOn} onChange={(v) => { setExchangeOn(v); if (v && exchange.length === 0) setExchange([newExchange(settings)]) }} label={exchangeOn ? 'On' : 'Off'} /></div>} />
              {exchangeOn && (
                <div className="space-y-3">
                  {exchange.map((ex, i) => {
                    const setEx = (patch) => setExchange((l) => l.map((x) => (x._k === ex._k ? { ...x, ...patch } : x)))
                    return (
                      <div key={ex._k} className="grid grid-cols-2 items-end gap-3 rounded-2xl border border-dashed border-gold-300 bg-gold-50/40 p-4 sm:grid-cols-6">
                        <Input className="col-span-2" label="Description" value={ex.description} onChange={(e) => setEx({ description: e.target.value })} />
                        <Select label="Metal" value={ex.metal} options={[{ value: 'GOLD', label: 'Gold' }, { value: 'SILVER', label: 'Silver' }]}
                          onChange={(e) => { const m = e.target.value; const p = m === 'GOLD' ? '22K' : '999'; setEx({ metal: m, purity: p, rate: rateFor(settings, m, p), description: m === 'GOLD' ? 'Old Gold' : 'Old Silver' }) }} />
                        <Input label="Weight" type="number" step="0.001" suffix="g" value={ex.weight} onChange={(e) => setEx({ weight: e.target.value })} />
                        <Input label="Less %" type="number" step="0.01" suffix="%" value={ex.deductionPercent} onChange={(e) => setEx({ deductionPercent: e.target.value })} />
                        <Input label="Rate / g" type="number" step="0.01" prefix="₹" value={ex.rate} onChange={(e) => setEx({ rate: e.target.value })} />
                        <div className="col-span-2 flex items-center justify-between sm:col-span-6">
                          <span className="text-sm text-ink-500">Value: <b className="text-ink-900">{money(bill.exRows[i] ?? 0, sym)}</b></span>
                          <button type="button" onClick={() => setExchange((l) => l.filter((x) => x._k !== ex._k))} className="text-xs font-semibold text-rose-500 hover:underline">Remove</button>
                        </div>
                      </div>
                    )
                  })}
                  <Button size="sm" variant="soft" icon={Plus} onClick={() => setExchange((l) => [...l, newExchange(settings)])}>Add exchange item</Button>
                </div>
              )}
            </Card>
          )}

          <Card className="p-6">
            <Textarea label="Notes (printed on bill)" placeholder="e.g. Order delivery date, special instructions…" value={notes} onChange={(e) => setNotes(e.target.value)} />
          </Card>
        </div>

        {/* ---------------- Right: summary ---------------- */}
        <div id="bill-summary" className="scroll-mt-4 xl:sticky xl:top-8 xl:self-start">
          <div className="relative overflow-hidden rounded-[2rem] bg-ink-950 p-6 text-white shadow-[0_30px_60px_-25px_rgb(16_14_10/0.9)]">
            <div className="pointer-events-none absolute -top-24 -right-24 size-64 rounded-full bg-gold-500/25 blur-3xl" />
            <div className="relative">
              <div className="mb-5 flex items-center justify-between">
                <h3 className="flex items-center gap-2 font-display text-2xl font-semibold"><Receipt className="size-5 text-gold-300" /> Bill Summary</h3>
                {invoiceNumber && <span className="rounded-lg bg-white/10 px-2 py-1 text-xs font-semibold text-gold-200">{invoiceNumber}</span>}
              </div>

              <label className="mb-4 block">
                <span className="mb-1.5 flex items-center gap-1.5 text-[11px] font-semibold uppercase tracking-wider text-white/40"><CalendarDays className="size-3.5" /> Bill Date</span>
                <input type="date" value={invoiceDate} onChange={(e) => setInvoiceDate(e.target.value)} className="w-full rounded-xl border border-white/10 bg-white/5 px-3.5 py-2.5 text-sm text-white outline-none [color-scheme:dark] focus:border-gold-400" />
              </label>

              <div className="space-y-2.5 text-sm">
                <Row l="Metal Value" v={money(bill.metalTotal, sym)} />
                <Row l="Making Charges" v={money(bill.makingTotal, sym)} />
                {bill.otherCharges > 0 && <Row l="Stone + Hallmark" v={money(bill.otherCharges, sym)} />}
                <div className="flex items-center justify-between gap-3">
                  <span className="text-white/50">Discount</span>
                  <div className="relative w-32">
                    <span className="absolute inset-y-0 left-3 flex items-center text-white/40">{sym}</span>
                    <input type="number" value={discount} onChange={(e) => setDiscount(e.target.value)} placeholder="0" className="w-full rounded-lg border border-white/10 bg-white/5 py-1.5 pr-3 pl-7 text-right text-sm outline-none focus:border-gold-400" />
                  </div>
                </div>
                <div className="my-3 border-t border-dashed border-white/15" />
                <Row l="Taxable Amount" v={money(bill.taxable, sym)} strong />

                {settings.gstEnabled && (
                  <div className="pt-1">
                    <div className="mb-2 grid grid-cols-3 gap-1 rounded-xl bg-white/5 p-1">
                      {[['CGST_SGST', 'CGST+SGST'], ['IGST', 'IGST'], ['NONE', 'No GST']].map(([v, l]) => (
                        <button key={v} type="button" onClick={() => setGstType(v)}
                          className={cx('rounded-lg py-1.5 text-[11px] font-bold transition', gstType === v ? 'bg-gold-gradient text-ink-950' : 'text-white/50 hover:text-white')}>
                          {l}
                        </button>
                      ))}
                    </div>
                    {bill.gstType === 'CGST_SGST' && (<>
                      <Row l={`CGST @ ${bill.gstPct / 2}%`} v={money(bill.cgst, sym)} />
                      <Row l={`SGST @ ${bill.gstPct / 2}%`} v={money(bill.sgst, sym)} />
                    </>)}
                    {bill.gstType === 'IGST' && <Row l={`IGST @ ${bill.gstPct}%`} v={money(bill.igst, sym)} />}
                  </div>
                )}
                {bill.exchangeTotal > 0 && <Row l="Less: Old Gold Exchange" v={`− ${money(bill.exchangeTotal, sym)}`} accent />}
                {bill.roundOff !== 0 && <Row l="Round Off" v={money(bill.roundOff, sym)} />}
              </div>

              <div className="mt-5 rounded-2xl border border-gold-400/30 bg-gradient-to-br from-gold-400/20 to-gold-700/5 p-4">
                <div className="text-[11px] font-bold uppercase tracking-[0.2em] text-gold-200/70">Grand Total</div>
                <div className="text-gold-gradient text-4xl font-extrabold tracking-tight">{money(bill.grandTotal, sym)}</div>
              </div>

              <div className="mt-5">
                <span className="mb-1.5 flex items-center gap-1.5 text-[11px] font-semibold uppercase tracking-wider text-white/40"><Wallet className="size-3.5" /> Payment</span>
                <div className="mb-3 grid grid-cols-5 gap-1 rounded-xl bg-white/5 p-1">
                  {PAYMENT_MODES.map((m) => (
                    <button key={m} type="button" onClick={() => setPaymentMode(m)}
                      className={cx('rounded-lg py-1.5 text-[10px] font-bold transition', paymentMode === m ? 'bg-white text-ink-950' : 'text-white/50 hover:text-white')}>
                      {m}
                    </button>
                  ))}
                </div>
                <div className="flex items-center gap-3">
                  <div className="relative flex-1">
                    <span className="absolute inset-y-0 left-3 flex items-center text-white/40">{sym}</span>
                    <input type="number" value={paidTouched ? amountPaid : bill.grandTotal} onChange={(e) => { setPaidTouched(true); setAmountPaid(e.target.value) }}
                      className="w-full rounded-xl border border-white/10 bg-white/5 py-2.5 pr-3 pl-7 text-sm font-semibold outline-none focus:border-gold-400" />
                  </div>
                  <button type="button" onClick={() => { setPaidTouched(false); setAmountPaid('') }} className="text-xs font-semibold text-gold-300 hover:underline">Full</button>
                </div>
                {balance > 0 && <p className="mt-2 text-xs font-semibold text-rose-300">Balance due: {money(balance, sym)}</p>}
              </div>

              <div className="mt-6 grid gap-2.5">
                <Button size="lg" icon={Printer} loading={saving} onClick={() => save(true)}>{editing ? 'Update & Print' : 'Save & Print Bill'}</Button>
                <Button size="lg" variant="outline" className="!border-white/15 !bg-white/5 !text-white hover:!bg-white/10" icon={Save} disabled={saving} onClick={() => save(false)}>
                  {editing ? 'Update Only' : 'Save Only'}
                </Button>
              </div>
            </div>
          </div>
        </div>
      </div>

      {/* Phone / tablet: total always visible at the bottom */}
      <div className="h-24 xl:hidden" />
      <div className="no-print fixed inset-x-0 bottom-0 z-30 border-t border-white/10 bg-ink-950/95 px-4 py-3 backdrop-blur-xl xl:hidden">
        <div className="mx-auto flex max-w-3xl items-center justify-between gap-3">
          <button type="button" onClick={() => document.getElementById('bill-summary')?.scrollIntoView({ behavior: 'smooth' })} className="text-left">
            <div className="text-[11px] font-semibold uppercase tracking-wider text-white/45">Grand total</div>
            <div className="text-gold-gradient text-2xl font-extrabold tabular-nums">{money(bill.grandTotal, sym)}</div>
          </button>
          <Button icon={Printer} loading={saving} onClick={() => save(true)}>{editing ? 'Update' : 'Save & Print'}</Button>
        </div>
      </div>
    </div>
  )
}

function Row({ l, v, strong, accent }) {
  return (
    <div className="flex items-center justify-between gap-3">
      <span className={strong ? 'font-semibold text-white' : 'text-white/50'}>{l}</span>
      <span className={cx('tabular-nums', strong && 'font-bold text-white', accent && 'font-semibold text-emerald-300')}>{v}</span>
    </div>
  )
}
