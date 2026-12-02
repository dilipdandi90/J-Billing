import { useCallback, useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { FilePlus2, History, MessageCircle, Pencil, Phone, Plus, Search, Trash2, Users } from 'lucide-react'
import { api } from '../lib/api'
import { fmtDate, initials, money, num } from '../lib/format'
import { whatsappUrl } from '../lib/share'
import { useToast } from '../context/ToastContext'
import { Badge, Button, Card, ConfirmModal, EmptyState, Input, Modal, PageHeader, PageLoader, Textarea } from '../components/ui'

const EMPTY = { name: '', mobile: '', email: '', address: '', gstin: '', pan: '', notes: '' }

export default function Customers() {
  const toast = useToast()
  const navigate = useNavigate()
  const [list, setList] = useState(null)
  const [q, setQ] = useState('')
  const [form, setForm] = useState(null) // null = closed
  const [saving, setSaving] = useState(false)
  const [del, setDel] = useState(null)
  const [history, setHistory] = useState(null)

  const load = useCallback(() => api.get('/customers', { q }).then(setList).catch(() => setList([])), [q])
  useEffect(() => {
    const t = setTimeout(load, 250)
    return () => clearTimeout(t)
  }, [load])

  const save = async () => {
    if (!form.name.trim()) return toast.error('Name is required')
    setSaving(true)
    try {
      if (form.id) await api.put(`/customers/${form.id}`, form)
      else await api.post('/customers', form)
      toast.success(form.id ? 'Customer updated' : 'Customer added')
      setForm(null)
      load()
    } catch (e) {
      toast.error(e.message)
    } finally {
      setSaving(false)
    }
  }

  const remove = async () => {
    setSaving(true)
    try {
      await api.del(`/customers/${del.id}`)
      toast.success('Customer deleted')
      setDel(null)
      load()
    } catch (e) {
      toast.error(e.message)
    } finally {
      setSaving(false)
    }
  }

  const openHistory = async (c) => {
    setHistory({ customer: c, invoices: null })
    try {
      const res = await api.get(`/customers/${c.id}`)
      setHistory(res)
    } catch (e) {
      toast.error(e.message)
      setHistory(null)
    }
  }

  const set = (k) => (e) => setForm({ ...form, [k]: e.target.value })

  return (
    <div>
      <PageHeader title="Customers" subtitle="Your customer book — saved automatically when you bill with a mobile number."
        actions={<Button icon={Plus} onClick={() => setForm(EMPTY)}>Add Customer</Button>} />

      <div className="relative mb-5 max-w-md">
        <Search className="absolute top-1/2 left-3.5 size-4 -translate-y-1/2 text-ink-400" />
        <input className="field pl-10" placeholder="Search name or mobile…" value={q} onChange={(e) => setQ(e.target.value)} />
      </div>

      {list === null ? <PageLoader /> : list.length === 0 ? (
        <Card><EmptyState icon={Users} title="No customers yet" text="Add a customer or create a bill with a mobile number." action={<Button icon={Plus} onClick={() => setForm(EMPTY)}>Add Customer</Button>} /></Card>
      ) : (
        <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
          {list.map((c, i) => (
            <Card key={c.id} style={{ animationDelay: `${Math.min(i, 10) * 40}ms` }} className="animate-fade-up group p-5 transition hover:-translate-y-1 hover:shadow-[0_20px_50px_-20px_rgb(80_60_20/0.3)]">
              <div className="flex items-start gap-3">
                <div className="grid size-12 shrink-0 place-items-center rounded-2xl bg-gold-gradient font-bold text-ink-950">{initials(c.name)}</div>
                <div className="min-w-0 flex-1">
                  <div className="truncate font-bold text-ink-900">{c.name}</div>
                  {c.mobile && <div className="flex items-center gap-1 text-sm text-ink-500"><Phone className="size-3" /> {c.mobile}</div>}
                  {c.address && <div className="truncate text-xs text-ink-400">{c.address}</div>}
                </div>
                {c.gstin && <Badge tone="gold">GST</Badge>}
              </div>
              <div className="mt-4 flex flex-wrap gap-1.5 border-t border-ink-100 pt-3">
                <Button size="sm" variant="soft" icon={History} onClick={() => openHistory(c)}>History</Button>
                {c.mobile && (
                  <a href={whatsappUrl(c.mobile, `Hello ${c.name},`)} target="_blank" rel="noreferrer"
                    className="grid size-9 place-items-center rounded-xl text-ink-400 transition hover:bg-emerald-50 hover:text-emerald-600"><MessageCircle className="size-4" /></a>
                )}
                <button onClick={() => setForm({ ...EMPTY, ...c })} className="grid size-9 place-items-center rounded-xl text-ink-400 transition hover:bg-gold-50 hover:text-gold-700"><Pencil className="size-4" /></button>
                <button onClick={() => setDel(c)} className="ml-auto grid size-9 place-items-center rounded-xl text-ink-300 transition hover:bg-rose-50 hover:text-rose-600"><Trash2 className="size-4" /></button>
              </div>
            </Card>
          ))}
        </div>
      )}

      <Modal open={!!form} onClose={() => setForm(null)} title={form?.id ? 'Edit Customer' : 'Add Customer'}
        footer={<><Button variant="ghost" onClick={() => setForm(null)}>Cancel</Button><Button loading={saving} onClick={save}>Save</Button></>}>
        {form && (
          <div className="grid gap-4 sm:grid-cols-2">
            <Input label="Name *" value={form.name} onChange={set('name')} autoFocus />
            <Input label="Mobile" maxLength={10} value={form.mobile || ''} onChange={(e) => setForm({ ...form, mobile: e.target.value.replace(/\D/g, '') })} />
            <Input label="Email" value={form.email || ''} onChange={set('email')} />
            <Input label="GSTIN" value={form.gstin || ''} onChange={(e) => setForm({ ...form, gstin: e.target.value.toUpperCase() })} />
            <Input className="sm:col-span-2" label="Address" value={form.address || ''} onChange={set('address')} />
            <Input label="PAN" value={form.pan || ''} onChange={(e) => setForm({ ...form, pan: e.target.value.toUpperCase() })} />
            <div />
            <Textarea className="sm:col-span-2" label="Notes" placeholder="Ring size, preferences, anniversary date…" value={form.notes || ''} onChange={set('notes')} />
          </div>
        )}
      </Modal>

      <Modal open={!!history} onClose={() => setHistory(null)} title={history?.customer?.name || 'History'} size="lg">
        {!history?.invoices ? <PageLoader /> : history.invoices.length === 0 ? (
          <EmptyState icon={History} title="No purchases yet" action={<Button size="sm" icon={FilePlus2} onClick={() => navigate('/invoices/new')}>Create Bill</Button>} />
        ) : (
          <>
            <div className="mb-4 grid grid-cols-3 gap-3">
              {[
                ['Bills', history.invoices.length],
                ['Total Spent', money(history.invoices.reduce((a, i) => a + num(i.grandTotal), 0))],
                ['Due', money(history.invoices.reduce((a, i) => a + num(i.balanceDue), 0))],
              ].map(([l, v]) => (
                <div key={l} className="rounded-2xl bg-ink-50 p-3">
                  <div className="text-[11px] font-semibold uppercase text-ink-400">{l}</div>
                  <div className="font-bold">{v}</div>
                </div>
              ))}
            </div>
            <div className="divide-y divide-ink-100">
              {history.invoices.map((i) => (
                <button key={i.id} onClick={() => navigate(`/invoices/${i.id}`)} className="flex w-full items-center justify-between px-1 py-3 text-left transition hover:bg-gold-50/60">
                  <div>
                    <div className="font-semibold">{i.invoiceNumber}</div>
                    <div className="text-xs text-ink-400">{fmtDate(i.invoiceDate)} · {i.itemCount} items</div>
                  </div>
                  <div className="text-right">
                    <div className="font-bold">{money(i.grandTotal)}</div>
                    <Badge tone={i.status}>{i.status}</Badge>
                  </div>
                </button>
              ))}
            </div>
          </>
        )}
      </Modal>

      <ConfirmModal open={!!del} onClose={() => setDel(null)} onConfirm={remove} loading={saving}
        title="Delete customer?" text={`${del?.name} will be removed from your customer book. Past invoices are kept.`} />
    </div>
  )
}
