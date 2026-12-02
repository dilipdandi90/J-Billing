import { useState } from 'react'
import { Check, Copy, Plus, Trash2, X } from 'lucide-react'
import { defaultPurity, MAKING_TYPES, METALS, purityOptions, rateFor } from '../lib/calc'
import { money, num } from '../lib/format'
import { Input, cx } from './ui'

function Step({ n, title, children, right }) {
  return (
    <div className="pt-5">
      <div className="mb-3 flex items-center justify-between gap-3">
        <div className="flex items-center gap-2.5">
          <span className="grid size-6 place-items-center rounded-full bg-gold-100 text-xs font-bold text-gold-800">{n}</span>
          <h4 className="text-[15px] font-semibold text-ink-800">{title}</h4>
        </div>
        {right}
      </div>
      {children}
    </div>
  )
}

function Chip({ active, children, onClick, className }) {
  return (
    <button
      type="button"
      onClick={onClick}
      className={cx(
        'inline-flex items-center gap-1.5 rounded-xl border px-3.5 py-2 text-sm font-semibold transition-all duration-200',
        active
          ? 'border-transparent bg-ink-950 text-gold-200 shadow-[0_6px_16px_-6px_rgb(16_14_10/0.6)]'
          : 'border-ink-200 bg-white text-ink-700 hover:-translate-y-0.5 hover:border-gold-400 hover:bg-gold-50',
        className,
      )}
    >
      {active && <Check className="size-3.5" />}
      {children}
    </button>
  )
}

/**
 * One item on the bill, laid out as simple steps:
 * 1. What was bought  2. Metal & purity  3. Weight  4. Price  → item total.
 */
export default function ItemCard({ item, index, calc, settings, itemTypes, onAddType, onAddPurity, onChange, onRemove, onDuplicate, canRemove }) {
  const [adding, setAdding] = useState(false)
  const [newType, setNewType] = useState('')
  const [addingPurity, setAddingPurity] = useState(false)
  const [newPurity, setNewPurity] = useState('')
  const metalDef = METALS.find((m) => m.value === item.metal) || METALS[0]
  const set = (k) => (e) => onChange({ ...item, [k]: e.target.value })
  const sym = settings?.currencySymbol || '₹'

  // Show the current description / purity too if not in the lists (e.g. old bills)
  const types = item.description && !itemTypes.includes(item.description) ? [...itemTypes, item.description] : itemTypes
  const basePurities = purityOptions(settings, item.metal)
  const purities = item.purity && !basePurities.includes(item.purity) ? [...basePurities, item.purity] : basePurities

  const savePurity = async () => {
    const p = newPurity.trim()
    if (!p) return
    if (!basePurities.includes(p)) await onAddPurity(p)
    onChange({ ...item, purity: p, rate: rateFor(settings, item.metal, p) || item.rate })
    setNewPurity('')
    setAddingPurity(false)
  }

  const changeMetal = (metal) => {
    const purity = defaultPurity(settings, metal)
    onChange({
      ...item, metal, purity,
      rate: rateFor(settings, metal, purity),
      makingValue: num(metal === 'SILVER' ? settings?.defaultSilverMaking : settings?.defaultGoldMaking),
      hallmarkCharges: metal === 'GOLD' ? num(settings?.defaultHallmarkCharge) : '',
    })
  }

  const saveType = async () => {
    const name = newType.trim()
    if (!name) return
    await onAddType(name)
    onChange({ ...item, description: name })
    setNewType('')
    setAdding(false)
  }

  const makingSuffix = item.makingType === 'PERCENT' ? '%' : item.makingType === 'PER_GRAM' ? `${sym}/g` : sym

  return (
    <div className="animate-fade-up overflow-hidden rounded-2xl border border-ink-100 bg-white shadow-[0_2px_8px_-4px_rgb(0_0_0/0.06)] transition hover:border-gold-300">
      {/* Header */}
      <div className="flex items-center justify-between gap-3 border-b border-ink-100 bg-ink-50/50 px-5 py-3">
        <div className="flex items-center gap-3">
          <span className="grid size-8 place-items-center rounded-lg bg-ink-950 text-sm font-bold text-gold-200">{index + 1}</span>
          <div>
            <div className="text-base font-bold text-ink-900">
              {item.description || <span className="text-ink-400">Choose what was bought</span>}
            </div>
            <div className="text-xs text-ink-400">{metalDef.label} · {item.purity}</div>
          </div>
        </div>
        <div className="flex gap-1">
          <button type="button" title="Duplicate item" onClick={onDuplicate} className="grid size-9 place-items-center rounded-lg text-ink-400 transition hover:bg-gold-50 hover:text-gold-700"><Copy className="size-4" /></button>
          {canRemove && <button type="button" title="Remove item" onClick={onRemove} className="grid size-9 place-items-center rounded-lg text-ink-400 transition hover:bg-rose-50 hover:text-rose-600"><Trash2 className="size-4" /></button>}
        </div>
      </div>

      <div className="px-5 pb-5">
        {/* 1. What */}
        <Step n={1} title="What did the customer buy?">
          <div className="flex flex-wrap gap-2">
            {types.map((t) => (
              <Chip key={t} active={item.description === t} onClick={() => onChange({ ...item, description: t })}>{t}</Chip>
            ))}
            {adding ? (
              <div className="flex items-center gap-1.5 rounded-xl border border-gold-400 bg-gold-50 p-1 pl-3">
                <input
                  autoFocus
                  className="w-36 bg-transparent text-sm font-semibold outline-none placeholder:text-ink-300"
                  placeholder="e.g. Kada, Jhumka"
                  value={newType}
                  onChange={(e) => setNewType(e.target.value.replace(/,/g, ''))}
                  onKeyDown={(e) => { if (e.key === 'Enter') { e.preventDefault(); saveType() } if (e.key === 'Escape') setAdding(false) }}
                />
                <button type="button" onClick={saveType} className="rounded-lg bg-ink-950 px-2.5 py-1.5 text-xs font-bold text-gold-200">Add</button>
                <button type="button" onClick={() => setAdding(false)} className="p-1 text-ink-400 hover:text-ink-800"><X className="size-4" /></button>
              </div>
            ) : (
              <Chip onClick={() => setAdding(true)} className="border-dashed !text-gold-700">
                <Plus className="size-4" /> New item type
              </Chip>
            )}
          </div>
        </Step>

        {/* 2. Metal & purity */}
        <Step n={2} title="Metal & purity">
          <div className="flex flex-wrap items-center gap-x-6 gap-y-3">
            <div className="flex flex-wrap gap-2">
              {METALS.map((m) => (
                <Chip key={m.value} active={item.metal === m.value} onClick={() => changeMetal(m.value)}>{m.label}</Chip>
              ))}
            </div>
            <div className="flex flex-wrap gap-2">
              {purities.map((p) => (
                <button
                  key={p}
                  type="button"
                  onClick={() => onChange({ ...item, purity: p, rate: rateFor(settings, item.metal, p) || item.rate })}
                  className={cx(
                    'min-w-14 rounded-xl border px-3 py-2 text-sm font-bold transition',
                    item.purity === p ? 'border-gold-500 bg-gold-gradient text-ink-950 shadow-[0_6px_16px_-6px_rgb(212_160_23/0.7)]' : 'border-ink-200 bg-white text-ink-600 hover:border-gold-400',
                  )}
                >
                  {p}
                </button>
              ))}
              {item.metal === 'SILVER' && onAddPurity && (addingPurity ? (
                <div className="flex items-center gap-1.5 rounded-xl border border-gold-400 bg-gold-50 p-1 pl-3">
                  <input
                    autoFocus
                    className="w-24 bg-transparent text-sm font-bold outline-none placeholder:text-ink-300"
                    placeholder="e.g. 950"
                    value={newPurity}
                    onChange={(e) => setNewPurity(e.target.value.replace(/,/g, ''))}
                    onKeyDown={(e) => { if (e.key === 'Enter') { e.preventDefault(); savePurity() } if (e.key === 'Escape') setAddingPurity(false) }}
                  />
                  <button type="button" onClick={savePurity} className="rounded-lg bg-ink-950 px-2.5 py-1.5 text-xs font-bold text-gold-200">Add</button>
                  <button type="button" onClick={() => setAddingPurity(false)} className="p-1 text-ink-400 hover:text-ink-800"><X className="size-4" /></button>
                </div>
              ) : (
                <button type="button" onClick={() => setAddingPurity(true)}
                  className="inline-flex items-center gap-1 rounded-xl border border-dashed border-ink-300 px-3 py-2 text-sm font-bold text-gold-700 transition hover:border-gold-400 hover:bg-gold-50">
                  <Plus className="size-4" /> Custom
                </button>
              ))}
            </div>
          </div>
          {item.metal === 'SILVER' && (
            <p className="mt-2 text-xs text-ink-400">Rate is worked out from your 999 silver rate. Enter fineness (950) or percent (95).</p>
          )}
        </Step>

        {/* 3. Weight */}
        <Step n={3} title="Weight (grams)">
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
            <Input label="Gross weight" type="number" step="0.001" suffix="g" placeholder="0.000" value={item.grossWeight} onChange={set('grossWeight')} />
            <Input label="Stone / less weight" type="number" step="0.001" suffix="g" placeholder="0.000" value={item.stoneWeight} onChange={set('stoneWeight')} />
            <div>
              <span className="field-label">Net weight</span>
              <div className="flex h-[46px] items-center justify-between rounded-xl bg-gold-50 px-3.5 ring-1 ring-gold-200">
                <span className="text-lg font-bold text-ink-900 tabular-nums">{calc.net.toFixed(3)}</span>
                <span className="text-sm font-semibold text-gold-700">g</span>
              </div>
            </div>
          </div>
        </Step>

        {/* 4. Price */}
        <Step n={4} title="Price & charges">
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-4">
            <Input label={`Rate per gram (${item.purity})`} type="number" step="0.01" prefix={sym} value={item.rate} onChange={set('rate')} />
            <div className="sm:col-span-1 lg:col-span-2">
              <span className="field-label">Making charges (majuri)</span>
              <div className="flex gap-2">
                <div className="flex shrink-0 rounded-xl bg-ink-100/80 p-1">
                  {MAKING_TYPES.map((t) => (
                    <button key={t.value} type="button" title={t.long} onClick={() => onChange({ ...item, makingType: t.value })}
                      className={cx('rounded-lg px-3 py-1.5 text-sm font-bold transition', item.makingType === t.value ? 'bg-white text-ink-900 shadow-sm' : 'text-ink-500 hover:text-ink-800')}>
                      {t.label}
                    </button>
                  ))}
                </div>
                <div className="relative min-w-0 flex-1">
                  <input type="number" step="0.01" className="field pr-12" value={item.makingValue} onChange={set('makingValue')} onWheel={(e) => e.currentTarget.blur()} />
                  <span className="pointer-events-none absolute inset-y-0 right-3.5 flex items-center text-sm font-medium text-ink-400">{makingSuffix}</span>
                </div>
              </div>
            </div>
            <Input label="Hallmark charge" type="number" step="0.01" prefix={sym} placeholder="0" value={item.hallmarkCharges} onChange={set('hallmarkCharges')} />
            <Input label="Stone charges" type="number" step="0.01" prefix={sym} placeholder="0" value={item.stoneCharges} onChange={set('stoneCharges')} />
            <Input label="Pieces" type="number" min="1" value={item.pieces} onChange={set('pieces')} />
            {settings?.showHuid && (
              <Input className="lg:col-span-2" label="HUID (hallmark ID)" placeholder="6 characters" maxLength={6} value={item.huid} onChange={(e) => onChange({ ...item, huid: e.target.value.toUpperCase() })} />
            )}
          </div>
        </Step>
      </div>

      {/* Item total */}
      <div className="flex flex-col gap-2 bg-ink-950 px-5 py-3.5 text-white sm:flex-row sm:items-center sm:justify-between">
        <div className="flex flex-wrap items-center gap-x-2 gap-y-1 text-sm text-white/55">
          <span>Metal <b className="font-semibold text-white">{money(calc.metalValue, sym)}</b></span>
          <span>+</span>
          <span>Making <b className="font-semibold text-white">{money(calc.making, sym)}</b></span>
          {calc.stoneCharges + calc.hallmark > 0 && (<><span>+</span><span>Other <b className="font-semibold text-white">{money(calc.stoneCharges + calc.hallmark, sym)}</b></span></>)}
        </div>
        <div className="flex items-baseline gap-2">
          <span className="text-xs font-semibold uppercase tracking-wider text-white/40">Item total</span>
          <span className="text-gold-gradient text-xl font-extrabold tabular-nums">{money(calc.amount, sym)}</span>
        </div>
      </div>
    </div>
  )
}
