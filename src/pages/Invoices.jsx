import { useEffect, useMemo, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { FileDown, FilePlus2, MessageCircle, ReceiptText, Search } from 'lucide-react'
import { api } from '../lib/api'
import { fmtDate, money, money0, num } from '../lib/format'
import { whatsappUrl } from '../lib/share'
import { Badge, Button, Card, EmptyState, PageHeader, PageLoader, Segmented } from '../components/ui'

const RANGES = [
  { value: 'all', label: 'All' },
  { value: 'today', label: 'Today' },
  { value: 'week', label: '7 Days' },
  { value: 'month', label: 'This Month' },
]

function rangeDates(r) {
  const iso = (d) => new Date(d.getTime() - d.getTimezoneOffset() * 60000).toISOString().slice(0, 10)
  const now = new Date()
  if (r === 'today') return { from: iso(now), to: iso(now) }
  if (r === 'week') return { from: iso(new Date(now.getTime() - 6 * 864e5)), to: iso(now) }
  if (r === 'month') return { from: iso(new Date(now.getFullYear(), now.getMonth(), 1)), to: iso(now) }
  return {}
}

export default function Invoices() {
  const navigate = useNavigate()
  const [list, setList] = useState(null)
  const [q, setQ] = useState('')
  const [status, setStatus] = useState('')
  const [range, setRange] = useState('all')

  useEffect(() => {
    const t = setTimeout(() => {
      api.get('/invoices', { q, status, ...rangeDates(range) }).then(setList).catch(() => setList([]))
    }, 250)
    return () => clearTimeout(t)
  }, [q, status, range])

  const totals = useMemo(() => {
    const l = list || []
    return {
      sales: l.reduce((a, i) => a + num(i.grandTotal), 0),
      received: l.reduce((a, i) => a + num(i.amountPaid), 0),
      due: l.reduce((a, i) => a + num(i.balanceDue), 0),
    }
  }, [list])

  const exportCsv = () => {
    const head = ['Invoice No', 'Date', 'Customer', 'Mobile', 'Items', 'Grand Total', 'Paid', 'Balance', 'Status', 'Mode']
    const rows = (list || []).map((i) => [i.invoiceNumber, i.invoiceDate, i.customerName, i.customerMobile || '', i.itemCount, i.grandTotal, i.amountPaid, i.balanceDue, i.status, i.paymentMode])
    const csv = [head, ...rows].map((r) => r.map((c) => `"${String(c ?? '').replace(/"/g, '""')}"`).join(',')).join('\n')
    const a = document.createElement('a')
    a.href = URL.createObjectURL(new Blob(['﻿' + csv], { type: 'text/csv' }))
    a.download = `invoices-${range}.csv`
    a.click()
  }

  return (
    <div>
      <PageHeader
        title="Invoices"
        subtitle="Search, filter, print and share all your bills."
        actions={<>
          <Button variant="outline" icon={FileDown} onClick={exportCsv} disabled={!list?.length}>Export CSV</Button>
          <Button icon={FilePlus2} onClick={() => navigate('/invoices/new')}>New Bill</Button>
        </>}
      />

      <div className="mb-5 grid grid-cols-3 gap-2 sm:gap-4">
        {[['Sales', totals.sales, 'text-ink-950'], ['Received', totals.received, 'text-emerald-600'], ['Due', totals.due, 'text-rose-600']].map(([l, v, c]) => (
          <Card key={l} className="px-3 py-3 sm:px-5 sm:py-4">
            <div className="text-[11px] font-semibold uppercase tracking-wider text-ink-400 sm:text-xs">{l}</div>
            <div className={`mt-1 truncate text-base font-bold sm:text-2xl ${c}`}>{money0(v)}</div>
          </Card>
        ))}
      </div>

      <Card className="overflow-hidden">
        <div className="flex flex-col gap-3 border-b border-ink-100 p-4 lg:flex-row lg:items-center">
          <div className="relative flex-1">
            <Search className="absolute top-1/2 left-3.5 size-4 -translate-y-1/2 text-ink-400" />
            <input className="field pl-10" placeholder="Search by invoice no, customer or mobile…" value={q} onChange={(e) => setQ(e.target.value)} />
          </div>
          <Segmented value={range} onChange={setRange} options={RANGES} />
          <Segmented value={status} onChange={setStatus} options={[{ value: '', label: 'Any' }, { value: 'PAID', label: 'Paid' }, { value: 'PARTIAL', label: 'Partial' }, { value: 'UNPAID', label: 'Unpaid' }]} />
        </div>

        {list === null ? <PageLoader /> : list.length === 0 ? (
          <EmptyState icon={ReceiptText} title="No invoices found" text="Try a different search or create a new bill."
            action={<Button icon={FilePlus2} onClick={() => navigate('/invoices/new')}>Create Bill</Button>} />
        ) : (
          <>
          {/* Phone: card list */}
          <div className="divide-y divide-ink-100 md:hidden">
            {list.map((i) => (
              <Link key={i.id} to={`/invoices/${i.id}`} className="flex items-center gap-3 px-4 py-3.5 active:bg-gold-50">
                <div className="min-w-0 flex-1">
                  <div className="flex items-center gap-2">
                    <span className="font-bold text-ink-900">{i.invoiceNumber}</span>
                    <Badge tone={i.status}>{i.status}</Badge>
                  </div>
                  <div className="truncate text-sm text-ink-600">{i.customerName}</div>
                  <div className="text-xs text-ink-400">{fmtDate(i.invoiceDate)} · {i.itemCount} item{i.itemCount === 1 ? '' : 's'}</div>
                </div>
                <div className="text-right">
                  <div className="font-bold text-ink-900">{money(i.grandTotal)}</div>
                  {num(i.balanceDue) > 0 && <div className="text-xs font-semibold text-rose-600">Due {money(i.balanceDue)}</div>}
                </div>
              </Link>
            ))}
          </div>
          {/* Tablet / desktop: table */}
          <div className="hidden overflow-x-auto md:block">
            <table className="w-full text-sm">
              <thead>
                <tr className="bg-ink-50/70 text-left text-[11px] font-bold uppercase tracking-wider text-ink-400">
                  <th className="px-5 py-3">Invoice</th>
                  <th className="px-5 py-3">Customer</th>
                  <th className="px-5 py-3 text-center">Items</th>
                  <th className="px-5 py-3 text-right">Total</th>
                  <th className="px-5 py-3 text-right">Balance</th>
                  <th className="px-5 py-3">Status</th>
                  <th className="px-5 py-3" />
                </tr>
              </thead>
              <tbody className="divide-y divide-ink-100">
                {list.map((i) => (
                  <tr key={i.id} onClick={() => navigate(`/invoices/${i.id}`)} className="cursor-pointer transition hover:bg-gold-50/50">
                    <td className="px-5 py-3.5">
                      <div className="font-bold text-ink-900">{i.invoiceNumber}</div>
                      <div className="text-xs text-ink-400">{fmtDate(i.invoiceDate)}</div>
                    </td>
                    <td className="px-5 py-3.5">
                      <div className="font-medium">{i.customerName}</div>
                      <div className="text-xs text-ink-400">{i.customerMobile}</div>
                    </td>
                    <td className="px-5 py-3.5 text-center text-ink-500">{i.itemCount}</td>
                    <td className="px-5 py-3.5 text-right font-bold">{money(i.grandTotal)}</td>
                    <td className={`px-5 py-3.5 text-right font-semibold ${num(i.balanceDue) > 0 ? 'text-rose-600' : 'text-ink-300'}`}>{money(i.balanceDue)}</td>
                    <td className="px-5 py-3.5"><Badge tone={i.status}>{i.status}</Badge></td>
                    <td className="px-5 py-3.5 text-right" onClick={(e) => e.stopPropagation()}>
                      <div className="flex justify-end gap-1">
                        {i.customerMobile && (
                          <a title="WhatsApp customer" target="_blank" rel="noreferrer"
                            href={whatsappUrl(i.customerMobile, `Dear ${i.customerName}, regarding invoice ${i.invoiceNumber} of ${money(i.grandTotal)}.`)}
                            className="grid size-8 place-items-center rounded-lg text-ink-400 transition hover:bg-emerald-50 hover:text-emerald-600">
                            <MessageCircle className="size-4" />
                          </a>
                        )}
                        <Link to={`/invoices/${i.id}`} className="rounded-lg px-3 py-1.5 text-xs font-semibold text-gold-700 transition hover:bg-gold-100">Open</Link>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          </>
        )}
      </Card>
    </div>
  )
}
