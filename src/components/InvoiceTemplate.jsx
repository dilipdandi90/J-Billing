import { forwardRef, useEffect, useState } from 'react'
import { amountInWords, fmtDate, num, plain } from '../lib/format'

const METAL_LABEL = { GOLD: 'Gold', SILVER: 'Silver', PLATINUM: 'Platinum', OTHER: '' }

/** UPI "scan to pay" QR as a data URL (null when no UPI id or nothing to pay). */
function useUpiQr(profile, amount, shopName) {
  // Amount is pre-filled only when something is still due
  const url = profile?.upiId
    ? `upi://pay?pa=${encodeURIComponent(profile.upiId)}&pn=${encodeURIComponent(shopName || '')}${amount > 0 ? `&am=${amount.toFixed(2)}` : ''}&cu=INR`
    : null
  const [qr, setQr] = useState({ url: null, src: null })
  useEffect(() => {
    if (!url) return
    let alive = true
    import('qrcode')
      .then((QR) => QR.toDataURL(url, { margin: 1, width: 220 }))
      .then((src) => alive && setQr({ url, src }))
      .catch(() => {})
    return () => { alive = false }
  }, [url])
  return url && qr.url === url ? qr.src : null
}

/**
 * Printable invoice. Rendered at a fixed A4 width so print, PDF and screen look identical.
 * `template` overrides settings.template (used for live preview).
 */
const InvoiceTemplate = forwardRef(function InvoiceTemplate({ invoice: inv, profile = {}, settings = {}, template }, ref) {
  const t = template || settings.template || 'royal'
  const accent = settings.accentColor || '#b8860b'
  const sym = settings.currencySymbol || '₹'
  const m = (v) => `${sym}${plain(v)}`
  const payable = num(inv.balanceDue)
  const qr = useUpiQr(settings.showBankDetails ? profile : null, payable, profile.shopName)

  const address = [profile.addressLine1, profile.addressLine2, [profile.city, profile.state].filter(Boolean).join(', '), profile.pincode]
    .filter(Boolean).join(', ')
  const contact = [profile.phone && `Ph: ${profile.phone}${profile.altPhone ? ' / ' + profile.altPhone : ''}`, profile.email, profile.website].filter(Boolean).join('  •  ')
  const regs = [profile.gstin && `GSTIN: ${profile.gstin}`, profile.pan && `PAN: ${profile.pan}`, profile.bisLicenseNo && `BIS Lic: ${profile.bisLicenseNo}`].filter(Boolean)

  const dark = t === 'royal'
  const isClassic = t === 'classic'
  const isModern = t === 'modern'
  const isMinimal = t === 'minimal'
  const items = inv.items || []
  const exch = inv.exchangeItems || []
  const totalGross = items.reduce((a, i) => a + num(i.grossWeight), 0)
  const totalNet = items.reduce((a, i) => a + num(i.netWeight), 0)

  const th = {
    padding: '8px 6px', fontSize: 10, fontWeight: 700, textTransform: 'uppercase', letterSpacing: '0.04em', textAlign: 'right',
    background: isMinimal ? 'transparent' : dark ? '#16130e' : `${accent}1a`,
    color: dark ? '#f4df95' : isMinimal ? '#555' : '#2a251e',
    borderBottom: isMinimal ? '1.5px solid #222' : isClassic ? `1px solid ${accent}` : 'none',
    border: isClassic ? `1px solid ${accent}66` : undefined,
  }
  const td = { padding: '7px 6px', fontSize: 11, textAlign: 'right', borderBottom: '1px solid #eee7da', border: isClassic ? `1px solid ${accent}33` : undefined, verticalAlign: 'top' }
  const left = { textAlign: 'left' }

  return (
    <div
      ref={ref}
      className="print-area"
      style={{
        width: 794, minHeight: 1050, margin: '0 auto', background: '#fff', color: '#1a1712', fontFamily: '"Inter", Arial, sans-serif',
        position: 'relative', boxSizing: 'border-box', display: 'flex',
        border: isClassic ? `2px double ${accent}` : undefined,
      }}
    >
      {isModern && <div style={{ width: 10, background: `linear-gradient(180deg, ${accent}, ${accent}88)` }} />}
      <div style={{ flex: 1, display: 'flex', flexDirection: 'column', padding: dark ? 0 : isClassic ? 28 : 36 }}>

        {/* ------------------------------------------------ Header */}
        <div
          style={dark
            ? { background: 'linear-gradient(135deg,#100e0a 0%,#2a251e 100%)', color: '#fff', padding: '28px 36px', position: 'relative', overflow: 'hidden' }
            : { paddingBottom: 16, borderBottom: isMinimal ? '1px solid #ddd' : `2px solid ${accent}`, textAlign: isClassic ? 'center' : 'left' }}
        >
          {dark && <div style={{ position: 'absolute', top: -80, right: -60, width: 240, height: 240, borderRadius: '50%', background: `${accent}55`, filter: 'blur(60px)' }} />}
          <div style={{ display: 'flex', alignItems: 'center', gap: 18, justifyContent: isClassic ? 'center' : 'space-between', position: 'relative', flexDirection: isClassic ? 'column' : 'row' }}>
            <div style={{ display: 'flex', alignItems: 'center', gap: 16, flexDirection: isClassic ? 'column' : 'row' }}>
              {profile.logo && <img src={profile.logo} alt="" style={{ width: 68, height: 68, objectFit: 'contain', borderRadius: 12, background: dark ? '#ffffff10' : 'transparent' }} />}
              <div>
                <div style={{ fontFamily: '"Cormorant Garamond", Georgia, serif', fontSize: 34, fontWeight: 700, lineHeight: 1.05, color: dark ? '#f4df95' : accent }}>
                  {profile.shopName || 'Your Shop Name'}
                </div>
                {profile.tagline && <div style={{ fontSize: 11, letterSpacing: '0.18em', textTransform: 'uppercase', opacity: 0.6, marginTop: 4 }}>{profile.tagline}</div>}
                {isClassic && <div style={{ fontSize: 11, marginTop: 6, opacity: 0.8 }}>{address}</div>}
                {isClassic && contact && <div style={{ fontSize: 11, opacity: 0.8 }}>{contact}</div>}
                {isClassic && regs.length > 0 && <div style={{ fontSize: 11, fontWeight: 700, marginTop: 2 }}>{regs.join('  |  ')}</div>}
              </div>
            </div>
            {!isClassic && (
              <div style={{ textAlign: 'right', fontSize: 11, lineHeight: 1.6, maxWidth: 300, opacity: dark ? 0.85 : 1 }}>
                <div>{address}</div>
                {contact && <div>{contact}</div>}
                {regs.map((r) => <div key={r} style={{ fontWeight: 700 }}>{r}</div>)}
              </div>
            )}
          </div>
        </div>

        <div style={{ padding: dark ? '0 36px 28px' : 0, display: 'flex', flexDirection: 'column', flex: 1 }}>
          {/* ------------------------------------------------ Title & meta */}
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', marginTop: 20, gap: 20 }}>
            <div style={{ flex: 1, padding: '12px 14px', borderRadius: isMinimal ? 0 : 10, background: isMinimal ? 'transparent' : '#faf7f0', border: isClassic ? `1px solid ${accent}55` : 'none' }}>
              <div style={{ fontSize: 10, fontWeight: 700, letterSpacing: '0.12em', textTransform: 'uppercase', color: accent }}>Bill To</div>
              <div style={{ fontSize: 15, fontWeight: 700, marginTop: 4 }}>{inv.customerName}</div>
              {inv.customerMobile && <div style={{ fontSize: 11 }}>Mobile: {inv.customerMobile}</div>}
              {inv.customerAddress && <div style={{ fontSize: 11 }}>{inv.customerAddress}</div>}
              {inv.customerGstin && <div style={{ fontSize: 11, fontWeight: 700 }}>GSTIN: {inv.customerGstin}</div>}
            </div>
            <div style={{ textAlign: 'right', minWidth: 220 }}>
              <div style={{ display: 'inline-block', padding: '5px 14px', borderRadius: 999, background: dark ? '#16130e' : accent, color: dark ? '#f4df95' : '#fff', fontSize: 12, fontWeight: 800, letterSpacing: '0.16em' }}>
                {settings.invoiceTitle || 'TAX INVOICE'}
              </div>
              <table style={{ marginLeft: 'auto', marginTop: 10, fontSize: 11.5, borderCollapse: 'collapse' }}>
                <tbody>
                  <tr><td style={{ padding: '2px 8px', color: '#7a6f5b' }}>Invoice No.</td><td style={{ fontWeight: 800 }}>{inv.invoiceNumber}</td></tr>
                  <tr><td style={{ padding: '2px 8px', color: '#7a6f5b' }}>Date</td><td style={{ fontWeight: 700 }}>{fmtDate(inv.invoiceDate)}</td></tr>
                  <tr><td style={{ padding: '2px 8px', color: '#7a6f5b' }}>Payment</td><td style={{ fontWeight: 700 }}>{inv.paymentMode} · {inv.status}</td></tr>
                  {profile.stateCode && <tr><td style={{ padding: '2px 8px', color: '#7a6f5b' }}>State Code</td><td style={{ fontWeight: 700 }}>{profile.stateCode}</td></tr>}
                </tbody>
              </table>
            </div>
          </div>

          {/* ------------------------------------------------ Items */}
          <table style={{ width: '100%', borderCollapse: 'collapse', marginTop: 18 }}>
            <thead>
              <tr>
                <th style={{ ...th, ...left, width: 22, borderTopLeftRadius: dark || isModern ? 8 : 0 }}>#</th>
                <th style={{ ...th, ...left }}>Description</th>
                <th style={th}>HSN</th>
                <th style={th}>Purity</th>
                <th style={th}>Gross Wt</th>
                <th style={th}>Net Wt</th>
                <th style={th}>Rate/g</th>
                <th style={th}>Making</th>
                <th style={th}>Other</th>
                <th style={{ ...th, borderTopRightRadius: dark || isModern ? 8 : 0 }}>Amount</th>
              </tr>
            </thead>
            <tbody>
              {items.map((it, i) => (
                <tr key={it.id || i}>
                  <td style={{ ...td, ...left }}>{i + 1}</td>
                  <td style={{ ...td, ...left }}>
                    <div style={{ fontWeight: 700 }}>{it.description}{it.pieces > 1 ? ` × ${it.pieces}` : ''}</div>
                    <div style={{ fontSize: 9.5, color: '#7a6f5b' }}>
                      {METAL_LABEL[it.metal]}{it.serialNumber ? ` · S/N ${it.serialNumber}` : ''}{num(it.stoneWeight) > 0 ? ` · Stone ${num(it.stoneWeight).toFixed(3)}g` : ''}
                      {settings.showHuid && it.huid ? ` · HUID ${it.huid}` : ''}
                    </div>
                  </td>
                  <td style={td}>{it.hsn}</td>
                  <td style={td}>{it.purity}</td>
                  <td style={td}>{num(it.grossWeight).toFixed(3)}</td>
                  <td style={{ ...td, fontWeight: 700 }}>{num(it.netWeight).toFixed(3)}</td>
                  <td style={td}>{plain(it.rate)}</td>
                  <td style={td}>
                    {plain(it.makingAmount)}
                    <div style={{ fontSize: 9, color: '#7a6f5b' }}>
                      {it.makingType === 'PERCENT' ? `@${num(it.makingValue)}%` : it.makingType === 'PER_GRAM' ? `@${num(it.makingValue)}/g` : 'fixed'}
                    </div>
                  </td>
                  <td style={td}>{plain(num(it.stoneCharges) + num(it.hallmarkCharges))}</td>
                  <td style={{ ...td, fontWeight: 800 }}>{plain(it.amount)}</td>
                </tr>
              ))}
              <tr>
                <td colSpan={4} style={{ ...td, ...left, fontWeight: 700, borderBottom: 'none' }}>Total</td>
                <td style={{ ...td, fontWeight: 700, borderBottom: 'none' }}>{totalGross.toFixed(3)}</td>
                <td style={{ ...td, fontWeight: 700, borderBottom: 'none' }}>{totalNet.toFixed(3)}</td>
                <td colSpan={3} style={{ ...td, borderBottom: 'none' }} />
                <td style={{ ...td, fontWeight: 800, borderBottom: 'none' }}>{plain(inv.subTotal)}</td>
              </tr>
            </tbody>
          </table>

          {exch.length > 0 && (
            <div style={{ marginTop: 10 }}>
              <div style={{ fontSize: 10, fontWeight: 700, letterSpacing: '0.1em', textTransform: 'uppercase', color: accent, marginBottom: 4 }}>Old Gold / Silver Received</div>
              <table style={{ width: '100%', borderCollapse: 'collapse' }}>
                <tbody>
                  {exch.map((e, i) => (
                    <tr key={e.id || i}>
                      <td style={{ ...td, ...left }}>{e.description} ({e.purity || e.metal})</td>
                      <td style={td}>{num(e.weight).toFixed(3)} g</td>
                      <td style={td}>Less {num(e.deductionPercent)}%</td>
                      <td style={td}>@ {plain(e.rate)}</td>
                      <td style={{ ...td, fontWeight: 700 }}>{plain(e.value)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}

          {/* ------------------------------------------------ Totals */}
          <div style={{ display: 'flex', gap: 24, marginTop: 18, alignItems: 'flex-start' }}>
            <div style={{ flex: 1, fontSize: 11 }}>
              {settings.showAmountInWords && (
                <div style={{ padding: '10px 12px', background: isMinimal ? 'transparent' : '#faf7f0', borderRadius: 8, border: isMinimal ? '1px dashed #ccc' : 'none' }}>
                  <div style={{ fontSize: 9.5, fontWeight: 700, letterSpacing: '0.1em', textTransform: 'uppercase', color: '#7a6f5b' }}>Amount in words</div>
                  <div style={{ fontWeight: 700, marginTop: 2 }}>{amountInWords(inv.grandTotal)}</div>
                </div>
              )}
              {inv.notes && <div style={{ marginTop: 10 }}><b>Note:</b> {inv.notes}</div>}

              {settings.showBankDetails && (profile.bankName || profile.upiId) && (
                <div style={{ display: 'flex', gap: 14, marginTop: 12, alignItems: 'center' }}>
                  {qr && (
                    <div style={{ textAlign: 'center' }}>
                      <img src={qr} alt="UPI QR" style={{ width: 92, height: 92, border: `1px solid ${accent}55`, borderRadius: 8, padding: 3 }} />
                      <div style={{ fontSize: 8.5, fontWeight: 700, color: accent }}>SCAN TO PAY</div>
                    </div>
                  )}
                  <div style={{ lineHeight: 1.6 }}>
                    <div style={{ fontSize: 9.5, fontWeight: 700, letterSpacing: '0.1em', textTransform: 'uppercase', color: '#7a6f5b' }}>Bank Details</div>
                    {profile.bankName && <div>{profile.bankName}</div>}
                    {profile.accountName && <div>A/c Name: {profile.accountName}</div>}
                    {profile.accountNumber && <div>A/c No: <b>{profile.accountNumber}</b></div>}
                    {profile.ifsc && <div>IFSC: <b>{profile.ifsc}</b></div>}
                    {profile.upiId && <div>UPI: <b>{profile.upiId}</b></div>}
                  </div>
                </div>
              )}
            </div>

            <table style={{ width: 290, fontSize: 12, borderCollapse: 'collapse' }}>
              <tbody>
                <TRow l="Metal Value" v={m(inv.metalTotal)} />
                <TRow l="Making Charges" v={m(inv.makingTotal)} />
                {num(inv.otherCharges) > 0 && <TRow l="Stone / Hallmark" v={m(inv.otherCharges)} />}
                {num(inv.discount) > 0 && <TRow l="Discount" v={`− ${m(inv.discount)}`} />}
                <TRow l="Taxable Value" v={m(inv.taxableAmount)} bold />
                {inv.gstType === 'CGST_SGST' && <>
                  <TRow l={`CGST @ ${num(inv.gstPercent) / 2}%`} v={m(inv.cgst)} />
                  <TRow l={`SGST @ ${num(inv.gstPercent) / 2}%`} v={m(inv.sgst)} />
                </>}
                {inv.gstType === 'IGST' && <TRow l={`IGST @ ${num(inv.gstPercent)}%`} v={m(inv.igst)} />}
                {num(inv.exchangeTotal) > 0 && <TRow l="Less: Old Gold" v={`− ${m(inv.exchangeTotal)}`} />}
                {num(inv.roundOff) !== 0 && <TRow l="Round Off" v={m(inv.roundOff)} />}
                <tr>
                  <td colSpan={2} style={{ paddingTop: 8 }}>
                    <div style={{
                      display: 'flex', justifyContent: 'space-between', alignItems: 'center', padding: '10px 12px', borderRadius: isMinimal ? 0 : 10,
                      background: dark ? 'linear-gradient(135deg,#100e0a,#2a251e)' : isMinimal ? 'transparent' : accent,
                      borderTop: isMinimal ? '2px solid #111' : 'none', color: dark ? '#f4df95' : isMinimal ? '#111' : '#fff',
                    }}>
                      <span style={{ fontSize: 11, fontWeight: 800, letterSpacing: '0.12em' }}>GRAND TOTAL</span>
                      <span style={{ fontSize: 18, fontWeight: 800 }}>{m(inv.grandTotal)}</span>
                    </div>
                  </td>
                </tr>
                <TRow l="Amount Paid" v={m(inv.amountPaid)} />
                {num(inv.balanceDue) > 0 && <TRow l="Balance Due" v={m(inv.balanceDue)} bold red />}
              </tbody>
            </table>
          </div>

          <div style={{ flex: 1 }} />

          {/* ------------------------------------------------ Footer */}
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-end', gap: 24, marginTop: 24, paddingTop: 14, borderTop: '1px solid #eee7da' }}>
            <div style={{ flex: 1, fontSize: 9.5, color: '#615848', whiteSpace: 'pre-line', lineHeight: 1.55 }}>
              {settings.termsAndConditions && <><b style={{ color: '#1a1712' }}>Terms &amp; Conditions</b>{'\n'}{settings.termsAndConditions}</>}
            </div>
            {(settings.showSignature !== false || inv.ownerSignature || profile.signature) && (
              <div style={{ textAlign: 'center', minWidth: 165 }}>
                {(inv.ownerSignature || profile.signature) ? <img src={inv.ownerSignature || profile.signature} alt="" style={{ height: 48, objectFit: 'contain', margin: '0 auto', display: 'block' }} /> : <div style={{ height: 48 }} />}
                <div style={{ borderTop: '1px solid #1a1712', paddingTop: 4, fontSize: 10.5, fontWeight: 700 }}>For {profile.shopName || 'Shop'}</div>
                <div style={{ fontSize: 9, color: '#7a6f5b' }}>Owner / Authorised Signatory</div>
              </div>
            )}
            {(settings.showCustomerSignature !== false || inv.customerSignature) && (
              <div style={{ textAlign: 'center', minWidth: 165 }}>
                {inv.customerSignature ? <img src={inv.customerSignature} alt="" style={{ height: 48, objectFit: 'contain', margin: '0 auto', display: 'block' }} /> : <div style={{ height: 48 }} />}
                <div style={{ borderTop: '1px solid #1a1712', paddingTop: 4, fontSize: 10.5, fontWeight: 700 }}>Customer Signature</div>
                <div style={{ fontSize: 9, color: '#7a6f5b' }}>{inv.customerName}</div>
              </div>
            )}
          </div>
          {settings.footerNote && (
            <div style={{ textAlign: 'center', marginTop: 14, fontSize: 11, fontWeight: 600, color: accent, fontStyle: 'italic' }}>{settings.footerNote}</div>
          )}
        </div>
      </div>
    </div>
  )
})

function TRow({ l, v, bold, red }) {
  return (
    <tr>
      <td style={{ padding: '3px 0', color: bold ? '#1a1712' : '#615848', fontWeight: bold ? 700 : 400 }}>{l}</td>
      <td style={{ padding: '3px 0', textAlign: 'right', fontWeight: bold ? 800 : 600, color: red ? '#be123c' : '#1a1712' }}>{v}</td>
    </tr>
  )
}

export default InvoiceTemplate
