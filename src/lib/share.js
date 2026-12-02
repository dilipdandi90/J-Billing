// Printing / PDF / sharing helpers for bills.
import { money } from './format'

/** Render a DOM node to an A4 PDF (multi-page if needed). Returns a jsPDF instance. */
export async function buildPdf(node) {
  const [{ default: html2canvas }, { jsPDF }] = await Promise.all([import('html2canvas-pro'), import('jspdf')])
  // Capture at full A4 size even if the bill is shrunk to fit a phone screen
  const fit = node.closest('.fit-inner')
  const prevTransform = fit?.style.transform
  if (fit) fit.style.transform = 'none'
  let canvas
  try {
    canvas = await html2canvas(node, { scale: 2, backgroundColor: '#ffffff', useCORS: true, logging: false })
  } finally {
    if (fit) fit.style.transform = prevTransform
  }
  const pdf = new jsPDF({ unit: 'mm', format: 'a4', orientation: 'portrait' })
  const pageW = pdf.internal.pageSize.getWidth()
  const pageH = pdf.internal.pageSize.getHeight()
  const margin = 6
  const imgW = pageW - margin * 2
  const imgH = (canvas.height * imgW) / canvas.width
  const img = canvas.toDataURL('image/jpeg', 0.95)

  let y = margin
  let remaining = imgH
  pdf.addImage(img, 'JPEG', margin, y, imgW, imgH)
  remaining -= pageH - margin * 2
  while (remaining > 0) {
    pdf.addPage()
    y = margin - (imgH - remaining)
    pdf.addImage(img, 'JPEG', margin, y, imgW, imgH)
    remaining -= pageH - margin * 2
  }
  return pdf
}

export const pdfFileName = (inv) => `${inv.invoiceNumber || 'bill'}-${(inv.customerName || 'customer').replace(/[^\w]+/g, '_')}.pdf`

export async function downloadPdf(node, inv) {
  const pdf = await buildPdf(node)
  pdf.save(pdfFileName(inv))
}

/** Share the PDF file through the OS share sheet (mobile, some desktops). Returns false if unsupported. */
export async function sharePdfFile(node, inv, text) {
  const pdf = await buildPdf(node)
  const file = new File([pdf.output('blob')], pdfFileName(inv), { type: 'application/pdf' })
  if (navigator.canShare && navigator.canShare({ files: [file] })) {
    await navigator.share({ files: [file], title: `Invoice ${inv.invoiceNumber}`, text })
    return true
  }
  return false
}

export const publicBillUrl = (inv) => `${window.location.origin}/bill/${inv.shareToken}`

export function billMessage(inv, profile, symbol = '₹') {
  const lines = [
    `*${profile?.shopName || 'Invoice'}*`,
    `Dear ${inv.customerName},`,
    `Thank you for your purchase! 🙏`,
    ``,
    `🧾 Invoice: *${inv.invoiceNumber}*`,
    `📅 Date: ${inv.invoiceDate}`,
    `💰 Total: *${money(inv.grandTotal, symbol)}*`,
  ]
  if (Number(inv.balanceDue) > 0) lines.push(`⏳ Balance Due: ${money(inv.balanceDue, symbol)}`)
  if (inv.shareToken) lines.push(``, `View / download your bill:`, publicBillUrl(inv))
  if (profile?.phone) lines.push(``, `📞 ${profile.phone}`)
  return lines.join('\n')
}

/** WhatsApp click-to-chat link (opens WhatsApp app / web). */
export function whatsappUrl(mobile, text) {
  const digits = (mobile || '').replace(/\D/g, '')
  const phone = digits.length === 10 ? '91' + digits : digits
  return `https://wa.me/${phone}?text=${encodeURIComponent(text)}`
}
