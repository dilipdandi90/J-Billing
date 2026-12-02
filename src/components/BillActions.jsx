import { useState } from 'react'
import { Download, Link2, MessageCircle, Printer, Share2 } from 'lucide-react'
import { Button } from './ui'
import { useToast } from '../context/ToastContext'
import { billMessage, downloadPdf, publicBillUrl, sharePdfFile, whatsappUrl } from '../lib/share'

/** Print / PDF / WhatsApp / native share / copy-link buttons for a bill. */
export default function BillActions({ invoice, profile, settings, getNode, compact, showLink = true }) {
  const toast = useToast()
  const [busy, setBusy] = useState('')
  const sym = settings?.currencySymbol || '₹'

  const run = async (name, fn) => {
    setBusy(name)
    try {
      await fn()
    } catch (e) {
      if (e?.name !== 'AbortError') toast.error(e.message || 'Something went wrong')
    } finally {
      setBusy('')
    }
  }

  const pdf = () => run('pdf', async () => {
    await downloadPdf(getNode(), invoice)
    toast.success('PDF downloaded')
  })

  const share = () => run('share', async () => {
    const text = billMessage(invoice, profile, sym)
    const ok = await sharePdfFile(getNode(), invoice, text)
    if (!ok) {
      // Desktop fallback: share link via OS share sheet, else download PDF
      if (navigator.share && invoice.shareToken) {
        await navigator.share({ title: `Invoice ${invoice.invoiceNumber}`, text, url: publicBillUrl(invoice) })
      } else {
        await downloadPdf(getNode(), invoice)
        toast.info('Sharing not supported here — PDF downloaded instead')
      }
    }
  })

  const whatsapp = () => {
    window.open(whatsappUrl(invoice.customerMobile, billMessage(invoice, profile, sym)), '_blank', 'noopener')
  }

  const copyLink = async () => {
    try {
      await navigator.clipboard.writeText(publicBillUrl(invoice))
      toast.success('Bill link copied — send it to your customer')
    } catch {
      toast.error('Could not copy link')
    }
  }

  const size = compact ? 'sm' : 'md'
  return (
    <div className="no-print flex flex-wrap items-center gap-2">
      <Button size={size} variant="dark" icon={Printer} onClick={() => window.print()}>Print</Button>
      <Button size={size} variant="outline" icon={Download} loading={busy === 'pdf'} onClick={pdf}>PDF</Button>
      <Button size={size} className="!bg-none !bg-[#25D366] !text-white !shadow-[0_8px_20px_-8px_rgb(37_211_102/0.7)] hover:-translate-y-0.5" icon={MessageCircle} onClick={whatsapp}>
        WhatsApp
      </Button>
      <Button size={size} variant="outline" icon={Share2} loading={busy === 'share'} onClick={share}>Share</Button>
      {showLink && invoice.shareToken && <Button size={size} variant="ghost" icon={Link2} onClick={copyLink}>Copy Link</Button>}
    </div>
  )
}
