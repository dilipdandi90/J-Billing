import { useEffect, useRef, useState } from 'react'
import { useParams } from 'react-router-dom'
import { Download, FileX2, Printer } from 'lucide-react'
import { api } from '../lib/api'
import { downloadPdf } from '../lib/share'
import InvoiceTemplate from '../components/InvoiceTemplate'
import FitToWidth from '../components/FitToWidth'
import { Button, EmptyState, PageLoader } from '../components/ui'
import { useToast } from '../context/ToastContext'

/** Login-free bill page opened by customers from a shared link. */
export default function PublicBill() {
  const { token } = useParams()
  const ref = useRef(null)
  const toast = useToast()
  const [data, setData] = useState(null)
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  useEffect(() => {
    api.get(`/public/bills/${token}`).then(setData).catch((e) => setError(e.message))
  }, [token])

  if (error) return <EmptyState icon={FileX2} title="Bill not found" text="This link may be invalid or the bill was removed." />
  if (!data) return <PageLoader />

  const { invoice, profile, settings } = data
  const pdf = async () => {
    setBusy(true)
    try { await downloadPdf(ref.current, invoice) } catch (e) { toast.error(e.message) } finally { setBusy(false) }
  }

  return (
    <div className="min-h-screen px-3 py-6 sm:px-6">
      <div className="no-print mx-auto mb-5 flex max-w-[860px] flex-wrap items-center justify-between gap-3">
        <div>
          <div className="font-display text-3xl font-semibold">{profile.shopName}</div>
          <div className="text-sm text-ink-500">Invoice {invoice.invoiceNumber}</div>
        </div>
        <div className="flex gap-2">
          <Button variant="dark" icon={Printer} onClick={() => window.print()}>Print</Button>
          <Button icon={Download} loading={busy} onClick={pdf}>Download PDF</Button>
        </div>
      </div>
      <div className="print-wrap mx-auto max-w-[860px]">
        <FitToWidth>
          <div className="shadow-[0_30px_80px_-30px_rgb(16_14_10/0.45)]">
            <InvoiceTemplate ref={ref} invoice={invoice} profile={profile} settings={settings} />
          </div>
        </FitToWidth>
      </div>
    </div>
  )
}
