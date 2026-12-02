import { useRef, useState } from 'react'
import { useNavigate, useSearchParams } from 'react-router-dom'
import { Building2, ImagePlus, KeyRound, Landmark, PenLine, Save, Store, Trash2, UserRound } from 'lucide-react'
import { api } from '../lib/api'
import { useAuth } from '../context/AuthContext'
import { useToast } from '../context/ToastContext'
import { Button, Card, Input, PageHeader, PageLoader, SectionTitle } from '../components/ui'

const STATES = ['Andhra Pradesh', 'Arunachal Pradesh', 'Assam', 'Bihar', 'Chhattisgarh', 'Delhi', 'Goa', 'Gujarat', 'Haryana', 'Himachal Pradesh',
  'Jammu & Kashmir', 'Jharkhand', 'Karnataka', 'Kerala', 'Madhya Pradesh', 'Maharashtra', 'Manipur', 'Meghalaya', 'Mizoram', 'Nagaland',
  'Odisha', 'Punjab', 'Rajasthan', 'Sikkim', 'Tamil Nadu', 'Telangana', 'Tripura', 'Uttar Pradesh', 'Uttarakhand', 'West Bengal', 'Puducherry', 'Chandigarh', 'Ladakh']

/** Read an image file, downscale it, return a data URL (keeps DB small). */
function readImage(file, max = 400) {
  return new Promise((resolve, reject) => {
    const reader = new FileReader()
    reader.onerror = reject
    reader.onload = () => {
      const img = new Image()
      img.onload = () => {
        const scale = Math.min(1, max / Math.max(img.width, img.height))
        const c = document.createElement('canvas')
        c.width = Math.round(img.width * scale)
        c.height = Math.round(img.height * scale)
        c.getContext('2d').drawImage(img, 0, 0, c.width, c.height)
        resolve(c.toDataURL('image/png'))
      }
      img.onerror = reject
      img.src = reader.result
    }
    reader.readAsDataURL(file)
  })
}

function ImagePicker({ label, value, onChange, hint }) {
  const ref = useRef()
  return (
    <div>
      <span className="field-label">{label}</span>
      <div className="flex items-center gap-4">
        <button type="button" onClick={() => ref.current.click()}
          className="grid size-24 shrink-0 place-items-center overflow-hidden rounded-2xl border-2 border-dashed border-ink-200 bg-white transition hover:border-gold-400 hover:bg-gold-50">
          {value ? <img src={value} alt="" className="size-full object-contain p-1" /> : <ImagePlus className="size-7 text-ink-300" />}
        </button>
        <div className="space-y-2">
          <Button size="sm" variant="outline" onClick={() => ref.current.click()}>{value ? 'Change' : 'Upload'}</Button>
          {value && <Button size="sm" variant="ghost" icon={Trash2} onClick={() => onChange(null)}>Remove</Button>}
          {hint && <p className="text-xs text-ink-400">{hint}</p>}
        </div>
      </div>
      <input ref={ref} type="file" accept="image/*" hidden
        onChange={async (e) => { const f = e.target.files?.[0]; if (f) onChange(await readImage(f)); e.target.value = '' }} />
    </div>
  )
}

export default function Profile() {
  const { profile } = useAuth()
  if (!profile) return <PageLoader />
  return <ProfileForm />
}

function ProfileForm() {
  const { user, setUser, profile, setProfile } = useAuth()
  const toast = useToast()
  const navigate = useNavigate()
  const [params] = useSearchParams()
  const setup = params.get('setup') === '1'
  const [form, setForm] = useState(() => ({ ...profile }))
  const [ownerName, setOwnerName] = useState(user?.ownerName || '')
  const [saving, setSaving] = useState(false)
  const [pw, setPw] = useState({ currentPassword: '', newPassword: '' })

  const set = (k) => (e) => setForm({ ...form, [k]: e.target.value })
  const up = (k) => (e) => setForm({ ...form, [k]: e.target.value.toUpperCase() })

  const save = async () => {
    if (!form.shopName?.trim()) return toast.error('Shop name is required')
    if (!form.addressLine1?.trim()) return toast.error('Address is required')
    if (form.gstin && !/^[0-9]{2}[A-Z0-9]{13}$/.test(form.gstin)) return toast.error('GSTIN must be 15 characters (e.g. 27ABCDE1234F1Z5)')
    setSaving(true)
    try {
      const saved = await api.put(`/profile${api.qs({ ownerName })}`, form)
      setProfile(saved)
      setUser({ ...user, ownerName, shopName: saved.shopName })
      toast.success('Shop profile saved — it will appear on all your bills')
      if (setup) navigate('/settings?setup=1')
    } catch (e) {
      toast.error(e.message)
    } finally {
      setSaving(false)
    }
  }

  const changePw = async () => {
    try {
      await api.post('/me/password', pw)
      toast.success('Password changed')
      setPw({ currentPassword: '', newPassword: '' })
    } catch (e) {
      toast.error(e.message)
    }
  }

  return (
    <div>
      <PageHeader
        title={setup ? 'Set up your shop' : 'Shop Profile'}
        subtitle="These details are printed on the header & footer of every invoice."
        actions={<Button icon={Save} loading={saving} onClick={save}>Save Profile</Button>}
      />
      {setup && (
        <div className="animate-fade-up mb-6 rounded-2xl border border-gold-300 bg-gradient-to-r from-gold-50 to-white p-4 text-sm text-ink-700">
          <b>Step 1 of 2:</b> Add your shop name, address and GSTIN. Next you&apos;ll set today&apos;s gold rate and GST %.
        </div>
      )}

      <div className="grid gap-6 xl:grid-cols-[1fr_360px]">
        <div className="space-y-6">
          <Card className="p-6">
            <SectionTitle icon={Store} title="Shop Details" subtitle="Your brand on the bill" />
            <div className="grid gap-4 sm:grid-cols-2">
              <Input label="Shop Name *" placeholder="Lakshmi Jewellers" value={form.shopName || ''} onChange={set('shopName')} />
              <Input label="Tagline" placeholder="Since 1985 · 916 Hallmark Jewellery" value={form.tagline || ''} onChange={set('tagline')} />
              <Input label="Owner Name" value={ownerName} onChange={(e) => setOwnerName(e.target.value)} prefix={<UserRound className="size-4" />} />
              <Input label="Website" placeholder="www.myshop.com" value={form.website || ''} onChange={set('website')} />
            </div>
          </Card>

          <Card className="p-6">
            <SectionTitle icon={Building2} title="Address & Contact" />
            <div className="grid gap-4 sm:grid-cols-2">
              <Input className="sm:col-span-2" label="Address Line 1 *" placeholder="Shop No, Building, Street" value={form.addressLine1 || ''} onChange={set('addressLine1')} />
              <Input className="sm:col-span-2" label="Address Line 2" placeholder="Area, Landmark" value={form.addressLine2 || ''} onChange={set('addressLine2')} />
              <Input label="City" value={form.city || ''} onChange={set('city')} />
              <label className="block">
                <span className="field-label">State</span>
                <input className="field" list="states" value={form.state || ''} onChange={set('state')} placeholder="Maharashtra" />
                <datalist id="states">{STATES.map((s) => <option key={s} value={s} />)}</datalist>
              </label>
              <Input label="Pincode" maxLength={6} value={form.pincode || ''} onChange={set('pincode')} />
              <Input label="State Code" placeholder="27" maxLength={2} value={form.stateCode || ''} onChange={set('stateCode')} />
              <Input label="Phone" value={form.phone || ''} onChange={set('phone')} />
              <Input label="Alternate Phone" value={form.altPhone || ''} onChange={set('altPhone')} />
              <Input className="sm:col-span-2" label="Email" value={form.email || ''} onChange={set('email')} />
            </div>
          </Card>

          <Card className="p-6">
            <SectionTitle icon={Landmark} title="Tax & Bank Details" subtitle="GSTIN is required for a Tax Invoice" />
            <div className="grid gap-4 sm:grid-cols-2">
              <Input label="GSTIN" placeholder="27ABCDE1234F1Z5" maxLength={15} value={form.gstin || ''} onChange={(e) => {
                const g = e.target.value.toUpperCase()
                setForm({ ...form, gstin: g, stateCode: g.length >= 2 && !form.stateCode ? g.slice(0, 2) : form.stateCode })
              }} />
              <Input label="PAN" maxLength={10} value={form.pan || ''} onChange={up('pan')} />
              <Input label="BIS Hallmark License No." value={form.bisLicenseNo || ''} onChange={set('bisLicenseNo')} />
              <Input label="UPI ID" placeholder="shop@upi" hint="A 'Scan to Pay' QR is printed on bills" value={form.upiId || ''} onChange={set('upiId')} />
              <Input label="Bank Name" value={form.bankName || ''} onChange={set('bankName')} />
              <Input label="Account Holder" value={form.accountName || ''} onChange={set('accountName')} />
              <Input label="Account Number" value={form.accountNumber || ''} onChange={set('accountNumber')} />
              <Input label="IFSC" value={form.ifsc || ''} onChange={up('ifsc')} />
            </div>
          </Card>
        </div>

        <div className="space-y-6">
          <Card className="p-6">
            <SectionTitle icon={ImagePlus} title="Branding" />
            <div className="space-y-6">
              <ImagePicker label="Shop Logo" value={form.logo} onChange={(v) => setForm({ ...form, logo: v })} hint="PNG/JPG, square works best" />
              <ImagePicker label="Signature / Stamp" value={form.signature} onChange={(v) => setForm({ ...form, signature: v })} hint="Printed above 'Authorised Signatory'" />
            </div>
          </Card>

          {/* Live header preview */}
          <div className="relative overflow-hidden rounded-3xl bg-ink-950 p-6 text-white">
            <div className="pointer-events-none absolute -top-16 -right-16 size-48 rounded-full bg-gold-500/30 blur-3xl" />
            <div className="relative">
              <div className="mb-3 flex items-center gap-1.5 text-[10px] font-bold uppercase tracking-[0.2em] text-white/40"><PenLine className="size-3" /> Bill header preview</div>
              <div className="flex items-center gap-3">
                {form.logo && <img src={form.logo} alt="" className="size-12 rounded-xl bg-white/10 object-contain" />}
                <div>
                  <div className="text-gold-gradient font-brand text-3xl font-bold leading-none">{form.shopName || 'Your Shop'}</div>
                  {form.tagline && <div className="mt-1 text-[10px] uppercase tracking-[0.18em] text-white/50">{form.tagline}</div>}
                </div>
              </div>
              <div className="mt-3 text-xs leading-relaxed text-white/60">
                {[form.addressLine1, form.addressLine2, form.city, form.state, form.pincode].filter(Boolean).join(', ') || 'Address will appear here'}
                {form.gstin && <div className="font-semibold text-gold-200">GSTIN: {form.gstin}</div>}
              </div>
            </div>
          </div>

          <Card className="p-6">
            <SectionTitle icon={KeyRound} title="Change Password" />
            <div className="space-y-3">
              <Input label="Current Password" type="password" value={pw.currentPassword} onChange={(e) => setPw({ ...pw, currentPassword: e.target.value })} />
              <Input label="New Password" type="password" value={pw.newPassword} onChange={(e) => setPw({ ...pw, newPassword: e.target.value })} />
              <Button variant="dark" size="sm" disabled={!pw.currentPassword || pw.newPassword.length < 6} onClick={changePw}>Update Password</Button>
            </div>
          </Card>
        </div>
      </div>
    </div>
  )
}
