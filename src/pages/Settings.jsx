import { useEffect, useMemo, useState } from 'react'
import { useLocation, useNavigate, useSearchParams } from 'react-router-dom'
import { Coins, FileText, Gem, Hammer, LayoutTemplate, Percent, Plus, Save, ScrollText, Check, X } from 'lucide-react'
import { api } from '../lib/api'
import { calcBill, deriveGoldRates, getItemTypes, MAKING_TYPES, purityOptions } from '../lib/calc'
import { num, todayISO } from '../lib/format'
import { useAuth } from '../context/AuthContext'
import { useToast } from '../context/ToastContext'
import InvoiceTemplate from '../components/InvoiceTemplate'
import { TEMPLATES } from '../lib/templates'
import { Button, Card, Input, PageHeader, PageLoader, SectionTitle, Segmented, Select, Textarea, Toggle, cx } from '../components/ui'

const ACCENTS = ['#b8860b', '#9a3412', '#7c2d12', '#065f46', '#1e3a8a', '#6b21a8', '#be123c', '#1a1712']

/** Build a realistic sample invoice for the template preview. */
function sampleInvoice(s) {
  const items = [
    { description: 'Gold Necklace', metal: 'GOLD', purity: '22K', grossWeight: 24.5, stoneWeight: 0.5, rate: s.gold22Rate, makingType: s.defaultMakingType, makingValue: s.defaultGoldMaking, hallmarkCharges: s.defaultHallmarkCharge, huid: 'AB12CD', hsn: s.goldHsn, pieces: 1 },
    { description: 'Silver Anklet (pair)', metal: 'SILVER', purity: '925', grossWeight: 42, stoneWeight: 0, rate: num(s.silverRate) * 0.925 / 0.999, makingType: s.defaultMakingType, makingValue: s.defaultSilverMaking, hsn: s.silverHsn, pieces: 2 },
  ]
  const b = calcBill({ items, exchangeItems: [], discount: 0, gstType: s.defaultGstType, settings: s })
  return {
    invoiceNumber: `${s.invoicePrefix || ''}${String(s.nextInvoiceNumber || 1).padStart(4, '0')}`,
    invoiceDate: todayISO(), customerName: 'Priya Sharma', customerMobile: '9876543210', customerAddress: 'MG Road, Pune',
    paymentMode: 'UPI', status: 'PAID',
    items: items.map((it, i) => ({ ...it, netWeight: b.rows[i].net, metalValue: b.rows[i].metalValue, makingAmount: b.rows[i].making, amount: b.rows[i].amount })),
    exchangeItems: [],
    metalTotal: b.metalTotal, makingTotal: b.makingTotal, otherCharges: b.otherCharges, subTotal: b.subTotal, discount: 0,
    taxableAmount: b.taxable, gstType: b.gstType, gstPercent: b.gstPct, cgst: b.cgst, sgst: b.sgst, igst: b.igst,
    roundOff: b.roundOff, grandTotal: b.grandTotal, amountPaid: b.grandTotal, balanceDue: 0,
  }
}

export default function Settings() {
  const { setSettings } = useAuth()
  const [ready, setReady] = useState(false)
  // Always start from fresh server values (e.g. the next invoice number changes as bills are made)
  useEffect(() => {
    api.get('/settings').then(setSettings).catch(() => {}).finally(() => setReady(true))
  }, [setSettings])
  if (!ready) return <PageLoader />
  return <SettingsForm />
}

function ChipListEditor({ value, onChange, placeholder }) {
  const [text, setText] = useState('')
  const add = () => {
    const name = text.trim().replace(/,/g, '')
    if (name && !value.some((v) => v.toLowerCase() === name.toLowerCase())) onChange([...value, name])
    setText('')
  }
  return (
    <div>
      <div className="flex flex-wrap gap-2">
        {value.map((t) => (
          <span key={t} className="inline-flex items-center gap-1.5 rounded-xl border border-ink-200 bg-white py-1.5 pr-1.5 pl-3 text-sm font-semibold text-ink-700">
            {t}
            <button type="button" title={`Remove ${t}`} onClick={() => onChange(value.filter((v) => v !== t))}
              className="grid size-6 place-items-center rounded-lg text-ink-300 transition hover:bg-rose-50 hover:text-rose-600"><X className="size-3.5" /></button>
          </span>
        ))}
      </div>
      <div className="mt-3 flex gap-2">
        <input className="field max-w-xs" placeholder={placeholder} value={text} onChange={(e) => setText(e.target.value)}
          onKeyDown={(e) => { if (e.key === 'Enter') { e.preventDefault(); add() } }} />
        <Button variant="dark" icon={Plus} onClick={add}>Add</Button>
      </div>
    </div>
  )
}

function SettingsForm() {
  const { settings, setSettings, profile } = useAuth()
  const toast = useToast()
  const navigate = useNavigate()
  const location = useLocation()
  const [params] = useSearchParams()
  const setup = params.get('setup') === '1'
  const [s, setS] = useState(() => ({ ...settings }))
  const [autoCalc, setAutoCalc] = useState(true)
  const [saving, setSaving] = useState(false)

  // Jump to a section, e.g. /settings#rates from the sidebar rate card
  useEffect(() => {
    if (location.hash) document.querySelector(location.hash)?.scrollIntoView({ behavior: 'smooth', block: 'start' })
  }, [location.hash])

  const preview = useMemo(() => sampleInvoice(s), [s])

  const set = (k) => (e) => {
    const v = e.target.value
    if (k === 'gold24Rate' && autoCalc) {
      const d = deriveGoldRates(v)
      setS((p) => ({
        ...p,
        gold24Rate: v,
        gold22Rate: v === '' ? '' : d.gold22Rate,
        gold18Rate: v === '' ? '' : d.gold18Rate,
        gold14Rate: v === '' ? '' : d.gold14Rate,
      }))
      return
    }
    setS((p) => ({ ...p, [k]: v }))
  }
  const val = (k, v) => setS((p) => ({ ...p, [k]: v }))

  const save = async () => {
    setSaving(true)
    try {
      const numeric = ['gold24Rate', 'gold22Rate', 'gold18Rate', 'gold14Rate', 'silverRate', 'platinumRate', 'marketPremiumPercent', 'rateUpdateIntervalMinutes', 'gstPercent', 'defaultGoldMaking', 'defaultSilverMaking', 'defaultHallmarkCharge', 'nextInvoiceNumber']
      const body = { ...s }
      numeric.forEach((k) => { body[k] = num(body[k]) })
      const saved = await api.put('/settings', body)
      setSettings(saved)
      toast.success('Settings saved — new bills will use them automatically')
      if (setup) navigate('/invoices/new')
    } catch (e) {
      toast.error(e.message)
    } finally {
      setSaving(false)
    }
  }

  const gstHalf = num(s.gstPercent) / 2

  return (
    <div>
      <PageHeader
        title="Settings"
        subtitle="Control rates, GST, making charges, invoice numbering and bill design."
        actions={<Button icon={Save} loading={saving} onClick={save}>{setup ? 'Save & Create First Bill' : 'Save Settings'}</Button>}
      />
      {setup && (
        <div className="animate-fade-up mb-6 rounded-2xl border border-gold-300 bg-gradient-to-r from-gold-50 to-white p-4 text-sm text-ink-700">
          <b>Step 2 of 2:</b> Check today&apos;s rates and GST %. These fill into every bill automatically — you can still edit per bill.
        </div>
      )}

      <div className="grid gap-6 2xl:grid-cols-[1fr_520px]">
        <div className="space-y-6">
          {/* Rates */}
          <Card id="rates" className="scroll-mt-6 p-6">
            <SectionTitle icon={Coins} title="Today's Metal Rates" subtitle="Per gram · typing 24K automatically calculates 22K, 18K & 14K" />
            <div className="mb-4">
              <Toggle checked={autoCalc} onChange={(on) => {
                setAutoCalc(on)
                if (on && num(s.gold24Rate) > 0) setS((p) => ({ ...p, ...deriveGoldRates(s.gold24Rate) }))
              }} label="Auto-calculate 22K / 18K / 14K from 24K" description="Updates 22K (916), 18K (750), and 14K (585) live whenever 24K changes" />
            </div>
            <div className="grid grid-cols-2 gap-4 md:grid-cols-3">
              {[['gold24Rate', 'Gold 24K (999)'], ['gold22Rate', 'Gold 22K (916)'], ['gold18Rate', 'Gold 18K (750)'], ['gold14Rate', 'Gold 14K (585)'], ['silverRate', 'Silver (999)'], ['platinumRate', 'Platinum']].map(([k, l]) => (
                <Input key={k} label={l} type="number" step="0.01" prefix="₹" suffix="/g" value={s[k] ?? ''} onChange={set(k)} />
              ))}
            </div>
            <div className="mt-5 space-y-4 border-t border-ink-100 pt-4">
              <Toggle checked={s.autoSyncRates !== false} onChange={(v) => val('autoSyncRates', v)} label="Auto-update from live market gold rate" description="Live market refreshes every 1 minute · shop billing rates sync on schedule" />
              {s.autoSyncRates !== false && (
                <div className="grid gap-4 sm:grid-cols-2">
                  <div>
                    <span className="field-label">Update schedule</span>
                    <Segmented className="w-full" value={String(s.rateUpdateIntervalMinutes || '60')} onChange={(v) => val('rateUpdateIntervalMinutes', num(v))}
                      options={[{ value: '60', label: 'Every 1 hr' }, { value: '15', label: '15 min' }, { value: '1', label: '1 min' }]} />
                  </div>
                  <Input label="Local market adjustment (%)" type="number" step="0.1" suffix="%" value={s.marketPremiumPercent ?? 17} onChange={set('marketPremiumPercent')} hint="Added to international spot price (17% matches India retail rate)." />
                </div>
              )}
            </div>
          </Card>

          {/* GST */}
          <Card className="p-6">
            <SectionTitle icon={Percent} title="GST & Tax" subtitle="Applied automatically on the taxable value of every bill" />
            <div className="space-y-4">
              <Toggle checked={s.gstEnabled} onChange={(v) => val('gstEnabled', v)} label="Charge GST on bills" description="Turn off if you are not GST registered (composition / estimate bills)" />
              {s.gstEnabled && (
                <div className="grid gap-4 sm:grid-cols-2">
                  <Input label="GST Percent" type="number" step="0.01" suffix="%" value={s.gstPercent} onChange={set('gstPercent')} hint={`Split as CGST ${gstHalf}% + SGST ${gstHalf}% (or IGST ${num(s.gstPercent)}%)`} />
                  <div>
                    <span className="field-label">Default GST Type</span>
                    <Segmented className="w-full" value={s.defaultGstType} onChange={(v) => val('defaultGstType', v)} options={[{ value: 'CGST_SGST', label: 'CGST + SGST (same state)' }, { value: 'IGST', label: 'IGST (other state)' }]} />
                  </div>
                  <Input label="HSN Code — Gold" value={s.goldHsn || ''} onChange={set('goldHsn')} />
                  <Input label="HSN Code — Silver" value={s.silverHsn || ''} onChange={set('silverHsn')} />
                </div>
              )}
            </div>
          </Card>

          {/* Making */}
          <Card className="p-6">
            <SectionTitle icon={Hammer} title="Making Charges (Majuri)" subtitle="Default values for new items — editable per item" />
            <div className="grid gap-4 sm:grid-cols-2">
              <Select label="Default Making Type" value={s.defaultMakingType} options={MAKING_TYPES.map((t) => ({ value: t.value, label: t.long }))} onChange={set('defaultMakingType')} />
              <Input label="Hallmark Charge (per gold item)" type="number" prefix="₹" value={s.defaultHallmarkCharge} onChange={set('defaultHallmarkCharge')} />
              <Input label="Gold Making" type="number" step="0.01" value={s.defaultGoldMaking} onChange={set('defaultGoldMaking')} suffix={s.defaultMakingType === 'PERCENT' ? '%' : s.defaultMakingType === 'PER_GRAM' ? '₹/g' : '₹'} />
              <Input label="Silver Making" type="number" step="0.01" value={s.defaultSilverMaking} onChange={set('defaultSilverMaking')} suffix={s.defaultMakingType === 'PERCENT' ? '%' : s.defaultMakingType === 'PER_GRAM' ? '₹/g' : '₹'} />
            </div>
          </Card>

          {/* Item types */}
          <Card className="p-6">
            <SectionTitle icon={Gem} title="Item Types" subtitle="Shown as quick choices on every new bill — add your own like Kada, Jhumka, Toe Ring" />
            <ChipListEditor placeholder="Add item type, e.g. Kada" value={getItemTypes(s)} onChange={(list) => val('itemTypes', list.join(','))} />
          </Card>

          {/* Silver purities */}
          <Card className="p-6">
            <SectionTitle icon={Coins} title="Silver Purities" subtitle="Add your own, e.g. 950, 830 or 70. Rate is worked out from your 999 silver rate." />
            <ChipListEditor placeholder="Add purity, e.g. 950" value={purityOptions(s, 'SILVER')} onChange={(list) => val('silverPurities', list.join(','))} />
          </Card>

          {/* Invoice */}
          <Card className="p-6">
            <SectionTitle icon={FileText} title="Invoice Options" />
            <div className="grid gap-4 sm:grid-cols-3">
              <Input label="Invoice Prefix" value={s.invoicePrefix || ''} onChange={set('invoicePrefix')} placeholder="INV-" />
              <Input label="Next Number" type="number" min="1" value={s.nextInvoiceNumber} onChange={set('nextInvoiceNumber')} hint={`Next bill: ${s.invoicePrefix || ''}${String(s.nextInvoiceNumber || 1).padStart(4, '0')}`} />
              <Input label="Bill Title" value={s.invoiceTitle || ''} onChange={set('invoiceTitle')} placeholder="TAX INVOICE" />
              <Input label="Currency Symbol" value={s.currencySymbol || ''} onChange={set('currencySymbol')} />
            </div>
            <div className="mt-4 grid gap-3 sm:grid-cols-2">
              <Toggle checked={s.roundOff} onChange={(v) => val('roundOff', v)} label="Round off total" description="Round grand total to nearest rupee" />
              <Toggle checked={s.enableOldGoldExchange} onChange={(v) => val('enableOldGoldExchange', v)} label="Old gold exchange" description="Show exchange section on new bill" />
              <Toggle checked={s.showHuid} onChange={(v) => val('showHuid', v)} label="HUID field" description="BIS 6-digit hallmark unique ID" />
              <Toggle checked={s.showAmountInWords} onChange={(v) => val('showAmountInWords', v)} label="Amount in words" />
              <Toggle checked={s.showBankDetails} onChange={(v) => val('showBankDetails', v)} label="Bank details & UPI QR" />
              <Toggle checked={s.showSignature} onChange={(v) => val('showSignature', v)} label="Signature box" />
            </div>
          </Card>

          {/* Terms */}
          <Card className="p-6">
            <SectionTitle icon={ScrollText} title="Terms & Footer" />
            <div className="space-y-4">
              <Textarea label="Terms & Conditions" rows={5} value={s.termsAndConditions || ''} onChange={set('termsAndConditions')} />
              <Input label="Footer Note" value={s.footerNote || ''} onChange={set('footerNote')} />
            </div>
          </Card>
        </div>

        {/* Template */}
        <div className="2xl:sticky 2xl:top-8 2xl:self-start">
          <Card className="p-6">
            <SectionTitle icon={LayoutTemplate} title="Bill Template" subtitle="Live preview with your shop details" />
            <div className="grid grid-cols-2 gap-3">
              {TEMPLATES.map((t) => (
                <button key={t.value} type="button" onClick={() => val('template', t.value)}
                  className={cx('relative rounded-2xl border-2 p-3 text-left transition', s.template === t.value ? 'border-gold-500 bg-gold-50 shadow-[0_8px_24px_-12px_rgb(212_160_23/0.7)]' : 'border-ink-100 bg-white hover:border-gold-300')}>
                  {s.template === t.value && <span className="absolute top-2 right-2 grid size-5 place-items-center rounded-full bg-gold-gradient"><Check className="size-3 text-ink-950" /></span>}
                  <div className="text-sm font-bold">{t.label}</div>
                  <div className="text-xs text-ink-400">{t.desc}</div>
                </button>
              ))}
            </div>
            <div className="mt-4">
              <span className="field-label">Accent Color</span>
              <div className="flex flex-wrap items-center gap-2">
                {ACCENTS.map((c) => (
                  <button key={c} type="button" onClick={() => val('accentColor', c)} style={{ background: c }}
                    className={cx('size-8 rounded-full ring-offset-2 transition hover:scale-110', s.accentColor === c && 'ring-2 ring-ink-900')} />
                ))}
                <input type="color" value={s.accentColor || '#b8860b'} onChange={set('accentColor')} className="size-8 cursor-pointer rounded-full border-0 bg-transparent" />
              </div>
            </div>
            <div className="mt-5 h-[560px] overflow-hidden rounded-2xl bg-ink-100/70 p-3 ring-1 ring-ink-100">
              <div className="origin-top-left" style={{ transform: 'scale(0.58)', width: 794 }}>
                <InvoiceTemplate invoice={preview} profile={profile || {}} settings={s} />
              </div>
            </div>
          </Card>
        </div>
      </div>
    </div>
  )
}
