import { useState } from 'react'
import { Link, useLocation, useNavigate } from 'react-router-dom'
import { ArrowRight, Eye, EyeOff, Lock, User } from 'lucide-react'
import AuthShell from './AuthShell'
import { Button, Input } from '../components/ui'
import { useAuth } from '../context/AuthContext'
import { useToast } from '../context/ToastContext'

export default function Login() {
  const { login } = useAuth()
  const toast = useToast()
  const navigate = useNavigate()
  const location = useLocation()
  const [form, setForm] = useState({ identifier: '', password: '' })
  const [show, setShow] = useState(false)
  const [loading, setLoading] = useState(false)

  const submit = async (e) => {
    e.preventDefault()
    setLoading(true)
    try {
      const res = await login(form.identifier.trim(), form.password)
      toast.success(`Welcome back, ${res.user.ownerName}!`)
      navigate(res.profileComplete ? location.state?.from?.pathname || '/' : '/profile?setup=1', { replace: true })
    } catch (err) {
      toast.error(err.message)
    } finally {
      setLoading(false)
    }
  }

  return (
    <AuthShell title="Welcome back" subtitle="Sign in to manage your shop's billing.">
      <form onSubmit={submit} className="space-y-5">
        <Input
          label="Email or Mobile"
          placeholder="you@shop.com or 98XXXXXXXX"
          prefix={<User className="size-4" />}
          value={form.identifier}
          onChange={(e) => setForm({ ...form, identifier: e.target.value })}
          required
          autoFocus
        />
        <div className="relative">
          <Input
            label="Password"
            type={show ? 'text' : 'password'}
            placeholder="••••••••"
            prefix={<Lock className="size-4" />}
            value={form.password}
            onChange={(e) => setForm({ ...form, password: e.target.value })}
            required
          />
          <button type="button" onClick={() => setShow(!show)} className="absolute right-3 bottom-2.5 p-1 text-ink-400 hover:text-ink-700">
            {show ? <EyeOff className="size-4" /> : <Eye className="size-4" />}
          </button>
        </div>
        <Button type="submit" size="lg" className="w-full" loading={loading}>
          Sign In <ArrowRight className="size-4 transition-transform group-hover:translate-x-1" />
        </Button>
      </form>
      <p className="mt-8 text-center text-sm text-ink-500">
        New to J-Billing?{' '}
        <Link to="/signup" className="font-semibold text-gold-700 underline-offset-4 hover:underline">
          Create your shop account
        </Link>
      </p>
    </AuthShell>
  )
}
