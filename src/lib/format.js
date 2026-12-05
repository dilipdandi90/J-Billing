const inr = new Intl.NumberFormat('en-IN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
const inr0 = new Intl.NumberFormat('en-IN', { maximumFractionDigits: 0 })

export const num = (v) => {
  const n = typeof v === 'number' ? v : parseFloat(v)
  return Number.isFinite(n) ? n : 0
}

// Amounts: no ".00" for whole rupees (₹1,250); paise only when there are some (₹1,250.50)
const amt = (v) => { const n = Math.round(num(v) * 100) / 100; return Number.isInteger(n) ? inr0.format(n) : inr.format(n) }
export const money = (v, symbol = '₹') => `${symbol}${amt(v)}`
export const money0 = (v, symbol = '₹') => `${symbol}${inr0.format(num(v))}`
export const plain = (v) => amt(v)
export const grams = (v) => `${num(v).toFixed(3)} g`

export const fmtDate = (d) => {
  if (!d) return ''
  const date = typeof d === 'string' ? new Date(d.length === 10 ? d + 'T00:00:00' : d) : d
  return date.toLocaleDateString('en-IN', { day: '2-digit', month: 'short', year: 'numeric' })
}

export const fmtDateTime = (d) =>
  d ? new Date(d).toLocaleString('en-IN', { day: '2-digit', month: 'short', hour: '2-digit', minute: '2-digit' }) : ''

export const todayISO = () => {
  const d = new Date()
  const off = d.getTimezoneOffset()
  return new Date(d.getTime() - off * 60000).toISOString().slice(0, 10)
}

// ---------- Amount in words (Indian numbering system) ----------
const ONES = ['', 'One', 'Two', 'Three', 'Four', 'Five', 'Six', 'Seven', 'Eight', 'Nine', 'Ten', 'Eleven',
  'Twelve', 'Thirteen', 'Fourteen', 'Fifteen', 'Sixteen', 'Seventeen', 'Eighteen', 'Nineteen']
const TENS = ['', '', 'Twenty', 'Thirty', 'Forty', 'Fifty', 'Sixty', 'Seventy', 'Eighty', 'Ninety']

function twoDigits(n) {
  if (n < 20) return ONES[n]
  return TENS[Math.floor(n / 10)] + (n % 10 ? ' ' + ONES[n % 10] : '')
}
function threeDigits(n) {
  const h = Math.floor(n / 100)
  const r = n % 100
  return (h ? ONES[h] + ' Hundred' + (r ? ' ' : '') : '') + (r ? twoDigits(r) : '')
}

export function amountInWords(value) {
  let n = Math.round(num(value) * 100) / 100
  if (n === 0) return 'Zero Rupees Only'
  const negative = n < 0
  n = Math.abs(n)
  let rupees = Math.floor(n)
  const paise = Math.round((n - rupees) * 100)

  const parts = []
  const crore = Math.floor(rupees / 10000000); rupees %= 10000000
  const lakh = Math.floor(rupees / 100000); rupees %= 100000
  const thousand = Math.floor(rupees / 1000); rupees %= 1000
  if (crore) parts.push(threeDigits(crore) + ' Crore')
  if (lakh) parts.push(twoDigits(lakh) + ' Lakh')
  if (thousand) parts.push(twoDigits(thousand) + ' Thousand')
  if (rupees) parts.push(threeDigits(rupees))

  let words = (parts.join(' ') || 'Zero') + ' Rupees'
  if (paise) words += ' and ' + twoDigits(paise) + ' Paise'
  return (negative ? 'Minus ' : '') + words + ' Only'
}

export const initials = (name = '') =>
  name.split(' ').filter(Boolean).slice(0, 2).map((w) => w[0].toUpperCase()).join('') || 'J'
