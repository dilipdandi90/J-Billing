// Live bill calculation in the browser. Mirrors InvoiceService on the backend,
// which recalculates everything again when the bill is saved.
import { num } from './format'

const r2 = (v) => Math.round((v + Number.EPSILON) * 100) / 100
const r3 = (v) => Math.round((v + Number.EPSILON) * 1000) / 1000

export const METALS = [
  { value: 'GOLD', label: 'Gold', purities: ['24K', '22K', '18K', '14K'] },
  { value: 'SILVER', label: 'Silver', purities: ['999', '925', '800'] },
  { value: 'PLATINUM', label: 'Platinum', purities: ['950', '900'] },
  { value: 'OTHER', label: 'Other', purities: ['-'] },
]

// `label` is short for the compact item row; `long` is used in Settings.
export const MAKING_TYPES = [
  { value: 'PERCENT', label: '%', long: '% of metal value' },
  { value: 'PER_GRAM', label: '₹/g', long: '₹ per gram' },
  { value: 'FIXED', label: 'Fixed', long: 'Fixed ₹ per item' },
]

export const DEFAULT_ITEM_TYPES = ['Ring', 'Chain', 'Necklace', 'Bangle', 'Earrings', 'Pendant', 'Bracelet', 'Mangalsutra', 'Anklet', 'Nose Pin', 'Coin', 'Bar']

/** The shop's item catalogue (stored comma separated in settings.itemTypes). */
export function getItemTypes(settings) {
  const raw = settings?.itemTypes
  if (!raw) return DEFAULT_ITEM_TYPES
  return raw.split(',').map((s) => s.trim()).filter(Boolean)
}

/** Purity choices for a metal. Silver uses the shop's own list (settings.silverPurities). */
export function purityOptions(settings, metal) {
  if (metal === 'SILVER' && settings?.silverPurities) {
    const list = settings.silverPurities.split(',').map((s) => s.trim()).filter(Boolean)
    if (list.length) return list
  }
  return (METALS.find((m) => m.value === metal) || METALS[0]).purities
}

/** Default purity when switching metal. */
export const defaultPurity = (settings, metal) => (metal === 'GOLD' ? '22K' : purityOptions(settings, metal)[0])

/** A row with no weight, no stone charge and no fixed making is ignored (not billed). */
export const isEmptyItem = (it) =>
  num(it.grossWeight) <= 0 && num(it.stoneCharges) <= 0 && !(it.makingType === 'FIXED' && num(it.makingValue) > 0)

/** Derive 22K (916), 18K (750), and 14K (585) per-gram gold rates from a 24K rate. */
export function deriveGoldRates(gold24) {
  const g = num(gold24)
  if (g <= 0) return { gold22Rate: 0, gold18Rate: 0, gold14Rate: 0 }
  return {
    gold22Rate: Math.round(g * 0.916),
    gold18Rate: Math.round(g * 0.75),
    gold14Rate: Math.round(g * 0.585),
  }
}

export function formatCountdown(seconds) {
  const s = Math.max(0, Math.floor(num(seconds)))
  if (s < 60) return '<1m'
  const h = Math.floor(s / 3600)
  const m = Math.floor((s % 3600) / 60)
  return h > 0 ? `${h}h ${String(m).padStart(2, '0')}m` : `${m}m`
}

/** Direct live market fallback if the backend /rates/live endpoint is unavailable or un-deployed. */
export async function fetchLiveMarketDirect(premiumPercent = 0) {
  const [xauRes, xagRes, fxRes] = await Promise.all([
    fetch('https://api.gold-api.com/price/XAU'),
    fetch('https://api.gold-api.com/price/XAG').catch(() => null),
    fetch('https://open.er-api.com/v6/latest/USD').catch(() => null),
  ])
  if (!xauRes?.ok) throw new Error('Live gold price unavailable')
  const xau = await xauRes.json()
  const xauUsd = num(xau?.price)
  if (xauUsd <= 0) throw new Error('Invalid live gold price')

  let usdInr = 0
  if (fxRes?.ok) {
    const fx = await fxRes.json()
    usdInr = num(fx?.rates?.INR)
  }
  if (usdInr <= 0) {
    const fx2Res = await fetch('https://api.frankfurter.dev/v1/latest?base=USD&symbols=INR')
    if (fx2Res.ok) usdInr = num((await fx2Res.json())?.rates?.INR)
  }
  if (usdInr <= 0) throw new Error('USD/INR rate unavailable')

  const TROY_OZ = 31.1034768
  const mult = 1 + num(premiumPercent) / 100
  const gold24Rate = Math.round(((xauUsd * usdInr) / TROY_OZ) * mult)
  const derived = deriveGoldRates(gold24Rate)

  let silverRate = null
  if (xagRes?.ok) {
    const xagUsd = num((await xagRes.json())?.price)
    if (xagUsd > 0) silverRate = r2(((xagUsd * usdInr) / TROY_OZ) * mult)
  }
  return { gold24Rate, ...derived, silverRate, xauUsd, usdInr, fetchedAt: new Date().toISOString() }
}

/** Rate per gram for a metal + purity from today's rates in settings. */
export function rateFor(settings, metal, purity) {
  if (!settings) return 0
  if (metal === 'GOLD') {
    return num({ '24K': settings.gold24Rate, '22K': settings.gold22Rate, '18K': settings.gold18Rate, '14K': settings.gold14Rate }[purity] ?? settings.gold22Rate)
  }
  if (metal === 'SILVER') {
    // Silver rate in settings is for 999 fine silver; other purities are proportional.
    // Accepts fineness (925, 800) or percent (92.5, 80).
    const base = num(settings.silverRate)
    const n = parseFloat(String(purity).replace(/[^\d.]/g, ''))
    if (!Number.isFinite(n) || n <= 0) return base
    const fine = n > 100 ? n / 1000 : n / 100
    return r2((base * Math.min(fine, 1)) / 0.999)
  }
  if (metal === 'PLATINUM') return num(settings.platinumRate)
  return 0
}

export function calcItem(it) {
  if (isEmptyItem(it)) return { net: 0, metalValue: 0, making: 0, stoneCharges: 0, hallmark: 0, amount: 0 }
  const gross = r3(num(it.grossWeight))
  const stone = r3(num(it.stoneWeight))
  const net = r3(Math.max(gross - stone, 0))
  const rate = num(it.rate)
  const metalValue = r2(net * rate)
  const mv = num(it.makingValue)
  let making
  if (it.makingType === 'PER_GRAM') making = r2(net * mv)
  else if (it.makingType === 'FIXED') making = r2(mv)
  else making = r2((metalValue * mv) / 100)
  const stoneCharges = r2(num(it.stoneCharges))
  const hallmark = r2(num(it.hallmarkCharges))
  const amount = r2(metalValue + making + stoneCharges + hallmark)
  return { net, metalValue, making, stoneCharges, hallmark, amount }
}

export function calcExchange(ex) {
  const w = r3(num(ex.weight))
  const effective = (w * (100 - num(ex.deductionPercent))) / 100
  return r2(effective * num(ex.rate))
}

export function calcBill({ items, exchangeItems, discount, gstType, settings }) {
  let metalTotal = 0, makingTotal = 0, other = 0
  const rows = items.map((it) => {
    const c = calcItem(it)
    metalTotal += c.metalValue
    makingTotal += c.making
    other += c.stoneCharges + c.hallmark
    return c
  })
  const subTotal = r2(metalTotal + makingTotal + other)
  const disc = r2(Math.min(Math.max(num(discount), 0), subTotal))
  const taxable = r2(subTotal - disc)

  const type = settings?.gstEnabled ? gstType || settings.defaultGstType : 'NONE'
  const gstPct = type === 'NONE' ? 0 : num(settings?.gstPercent)
  const gst = r2((taxable * gstPct) / 100)
  let cgst = 0, sgst = 0, igst = 0
  if (type === 'IGST') igst = gst
  else if (type === 'CGST_SGST') {
    cgst = r2(gst / 2)
    sgst = r2(gst - cgst)
  }
  const totalWithTax = r2(taxable + cgst + sgst + igst)

  const exRows = (exchangeItems || []).map(calcExchange)
  const exchangeTotal = r2(exRows.reduce((a, b) => a + b, 0))
  const before = totalWithTax - exchangeTotal
  const grand = settings?.roundOff ? Math.round(before) : r2(before)
  const roundOff = r2(grand - before)

  return {
    rows, exRows,
    metalTotal: r2(metalTotal), makingTotal: r2(makingTotal), otherCharges: r2(other),
    subTotal, discount: disc, taxable, gstType: type, gstPct, cgst, sgst, igst,
    totalWithTax, exchangeTotal, roundOff, grandTotal: r2(grand),
  }
}
