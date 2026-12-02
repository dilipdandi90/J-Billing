import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { ArrowRight, Lock, Mail, Phone, Store, User } from 'lucide-react'
import AuthShell from './AuthShell'
import { Button, Input } from '../components/ui'
import { useAuth } from '../context/AuthContext'
import { useToast } from '../context/ToastContext'

export default function Signup() {
  const { signup } = useAuth()
  const toast = useToast()
  const navigate = useNavigate()
  const [form, setForm] = useState({ ownerName: '', shopName: '', email: '', mobile: '', password: '', confirm: '' })
  const [errors, setErrors] = useState({})
  const [loading, setLoading] = useState(false)
  const set = (k) => (e) => setForm({ ...form, [k]: e.target.value })

  const validate = () => {
    const e = {}
    if (!form.ownerName.trim()) e.ownerName = 'Required'
    if (!/^\S+@\S+\.\S+$/.test(form.email)) e.email = 'Enter a valid email'
    if (!/^[6-9]\d{9}$/.test(form.mobile)) e.mobile = 'Enter a valid 10-digit mobile'
    if (form.password.length < 6) e.password = 'Minimum 6 characters'
    if (form.password !== form.confirm) e.confirm = 'Passwords do not match'
    setErrors(e)
    return Object.keys(e).length === 0
  }

  const submit = async (e) => {
    e.preventDefault()
    if (!validate()) return
    setLoading(true)
    try {
      const data = { ...form }
      delete data.confirm
      await signup({ ...data, email: data.email.trim(), mobile: data.mobile.trim() })
      toast.success('Account created! Complete your shop profile to start billing.')
      navigate('/profile?setup=1', { replace: true })
    } catch (err) {
      toast.error(err.message)
    } finally {
      setLoading(false)
    }
  }

  return (
    <AuthShell title="Create account" subtitle="Set up your jewellery shop in under a minute.">
      <form onSubmit={submit} className="space-y-4" noValidate>
        <div className="grid gap-4 sm:grid-cols-2">
          <Input label="Owner Name" placeholder="Ramesh Kumar" prefix={<User className="size-4" />} value={form.ownerName} onChange={set('ownerName')} error={errors.ownerName} />
          <Input label="Shop Name" placeholder="Lakshmi Jewellers" prefix={<Store className="size-4" />} value={form.shopName} onChange={set('shopName')} />
        </div>
        <Input label="Mobile Number" placeholder="9876543210" inputMode="numeric" maxLength={10} prefix={<Phone className="size-4" />} value={form.mobile} onChange={(e) => setForm({ ...form, mobile: e.target.value.replace(/\D/g, '') })} error={errors.mobile} />
        <Input label="Email" type="email" placeholder="owner@shop.com" prefix={<Mail className="size-4" />} value={form.email} onChange={set('email')} error={errors.email} />
        <div className="grid gap-4 sm:grid-cols-2">
          <Input label="Password" type="password" placeholder="••••••" prefix={<Lock className="size-4" />} value={form.password} onChange={set('password')} error={errors.password} />
          <Input label="Confirm" type="password" placeholder="••••••" prefix={<Lock className="size-4" />} value={form.confirm} onChange={set('confirm')} error={errors.confirm} />
        </div>
        <Button type="submit" size="lg" className="mt-2 w-full" loading={loading}>
          Create Shop Account <ArrowRight className="size-4 transition-transform group-hover:translate-x-1" />
        </Button>
      </form>
      <p className="mt-8 text-center text-sm text-ink-500">
        Already have an account?{' '}
        <Link to="/login" className="font-semibold text-gold-700 underline-offset-4 hover:underline">Sign in</Link>
      </p>
    </AuthShell>
  )
}
