import { useEffect, useRef, useState } from 'react'
import { Link, useNavigate, useParams, useSearchParams } from 'react-router-dom'
import { ArrowLeft, IndianRupee, Palette, Pencil, Trash2 } from 'lucide-react'
import { api } from '../lib/api'
import { money, num } from '../lib/format'
import { useAuth } from '../context/AuthContext'
import { useToast } from '../context/ToastContext'
import InvoiceTemplate from '../components/InvoiceTemplate'
import { TEMPLATES } from '../lib/templates'
import BillActions from '../components/BillActions'
import FitToWidth from '../components/FitToWidth'
import { Badge, Button, ConfirmModal, Input, Modal, PageLoader, Segmented, cx } from '../components/ui'

export default function InvoiceView() {
  const { id } = useParams()
  const [params, setParams] = useSearchParams()
  const navigate = useNavigate()
  const toast = useToast()
  const { profile, settings } = useAuth()
  const ref = useRef(null)

  const [inv, setInv] = useState(null)
  const [template, setTemplate] = useState(null)
  const [payOpen, setPayOpen] = useState(false)
  const [pay, setPay] = useState({ amount: '', mode: 'CASH' })
  const [delOpen, setDelOpen] = useState(false)
  const [busy, setBusy] = useState(false)

  useEffect(() => {
    api.get(`/invoices/${id}`).then(setInv).catch((e) => { toast.error(e.message); navigate('/invoices') })
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [id])

  // Auto-open print dialog after "Save & Print"
  useEffect(() => {
    if (inv && params.get('print') === '1') {
      const t = setTimeout(() => { window.print(); setParams({}, { replace: true }) }, 600)
      return () => clearTimeout(t)
    }
  }, [inv, params, setParams])

  if (!inv || !settings) return <PageLoader />

  const recordPayment = async () => {
    setBusy(true)
    try {
      const updated = await api.post(`/invoices/${id}/payments`, { amount: num(pay.amount), mode: pay.mode })
      setInv(updated)
      setPayOpen(false)
      toast.success('Payment recorded')
    } catch (e) {
      toast.error(e.message)
    } finally {
      setBusy(false)
    }
  }

  const remove = async () => {
    setBusy(true)
    try {
      await api.del(`/invoices/${id}`)
      toast.success('Invoice deleted')
      navigate('/invoices')
    } catch (e) {
      toast.error(e.message)
      setBusy(false)
    }
  }

  return (
    <div>
      <div className="no-print mb-6 flex flex-col gap-4">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-center gap-3">
            <Link to="/invoices" className="grid size-10 place-items-center rounded-xl bg-white text-ink-600 ring-1 ring-ink-100 transition hover:text-ink-950 hover:ring-gold-300">
              <ArrowLeft className="size-5" />
            </Link>
            <div>
              <h1 className="flex items-center gap-3 font-display text-4xl font-semibold leading-none">
                {inv.invoiceNumber} <Badge tone={inv.status}>{inv.status}</Badge>
              </h1>
              <p className="mt-1 text-sm text-ink-500">
                {inv.customerName} · {money(inv.grandTotal)}
                {num(inv.balanceDue) > 0 && <span className="font-semibold text-rose-600"> · Due {money(inv.balanceDue)}</span>}
              </p>
            </div>
          </div>
          <div className="flex flex-wrap gap-2">
            {num(inv.balanceDue) > 0 && (
              <Button size="sm" icon={IndianRupee} onClick={() => { setPay({ amount: inv.balanceDue, mode: 'CASH' }); setPayOpen(true) }}>Record Payment</Button>
            )}
            <Button size="sm" variant="outline" icon={Pencil} onClick={() => navigate(`/invoices/${id}/edit`)}>Edit</Button>
            <Button size="sm" variant="ghost" icon={Trash2} className="hover:!bg-rose-50 hover:!text-rose-600" onClick={() => setDelOpen(true)}>Delete</Button>
          </div>
        </div>

        <div className="card flex flex-col gap-3 p-3 lg:flex-row lg:items-center lg:justify-between">
          <BillActions invoice={inv} profile={profile} settings={settings} getNode={() => ref.current} compact />
          <div className="flex items-center gap-2">
            <Palette className="size-4 text-ink-400" />
            <Segmented value={template || settings.template} onChange={setTemplate} options={TEMPLATES.map((t) => ({ value: t.value, label: t.label }))} />
          </div>
        </div>
      </div>

      <div className={cx('print-wrap rounded-3xl bg-ink-100/60 p-2 shadow-inner sm:p-8')}>
        <FitToWidth>
          <div className="shadow-[0_30px_80px_-30px_rgb(16_14_10/0.45)]">
            <InvoiceTemplate ref={ref} invoice={inv} profile={profile} settings={settings} template={template} />
          </div>
        </FitToWidth>
      </div>

      <Modal open={payOpen} onClose={() => setPayOpen(false)} title="Record Payment" size="sm"
        footer={<><Button variant="ghost" onClick={() => setPayOpen(false)}>Cancel</Button><Button loading={busy} onClick={recordPayment}>Save Payment</Button></>}>
        <p className="mb-4 text-sm text-ink-500">Balance due: <b className="text-ink-900">{money(inv.balanceDue)}</b></p>
        <Input label="Amount" type="number" prefix="₹" value={pay.amount} onChange={(e) => setPay({ ...pay, amount: e.target.value })} />
        <div className="mt-4">
          <span className="field-label">Mode</span>
          <Segmented className="w-full" value={pay.mode} onChange={(v) => setPay({ ...pay, mode: v })} options={['CASH', 'UPI', 'CARD', 'BANK'].map((m) => ({ value: m, label: m }))} />
        </div>
      </Modal>

      <ConfirmModal open={delOpen} onClose={() => setDelOpen(false)} onConfirm={remove} loading={busy}
        title="Delete invoice?" text={`Invoice ${inv.invoiceNumber} will be permanently deleted. This cannot be undone.`} />
    </div>
  )
}
