import { useEffect } from 'react'
import { Loader2, X } from 'lucide-react'

// eslint-disable-next-line react-refresh/only-export-components
export const cx = (...c) => c.filter(Boolean).join(' ')

/* ---------------------------------------------------------------- Button */
const variants = {
  gold:
    'text-ink-950 bg-gold-gradient shadow-[0_8px_24px_-8px_rgb(212_160_23/0.7),inset_0_1px_0_rgb(255_255_255/0.5)] hover:shadow-[0_12px_32px_-8px_rgb(212_160_23/0.85),inset_0_1px_0_rgb(255_255_255/0.5)] hover:-translate-y-0.5',
  dark:
    'text-gold-100 bg-gradient-to-b from-ink-800 to-ink-950 shadow-[0_8px_24px_-10px_rgb(16_14_10/0.8),inset_0_1px_0_rgb(255_255_255/0.08)] hover:-translate-y-0.5 hover:text-white',
  outline: 'text-ink-800 bg-white/80 border border-ink-200 hover:border-gold-400 hover:bg-gold-50 hover:text-ink-950',
  ghost: 'text-ink-600 hover:bg-ink-100/70 hover:text-ink-900',
  danger: 'text-white bg-gradient-to-b from-rose-500 to-rose-600 shadow-[0_8px_20px_-8px_rgb(225_29_72/0.6)] hover:-translate-y-0.5',
  soft: 'text-gold-800 bg-gold-100/80 hover:bg-gold-200/80',
}
const sizes = {
  sm: 'h-9 px-3.5 text-xs gap-1.5 rounded-xl',
  md: 'h-11 px-5 text-sm gap-2 rounded-xl',
  lg: 'h-13 px-7 text-[15px] gap-2.5 rounded-2xl',
  icon: 'size-10 rounded-xl',
}

export function Button({ variant = 'gold', size = 'md', loading, icon: Icon, className, children, disabled, ...rest }) {
  const shiny = variant === 'gold' || variant === 'dark'
  return (
    <button
      disabled={disabled || loading}
      className={cx(
        'group relative inline-flex items-center justify-center overflow-hidden font-semibold tracking-wide whitespace-nowrap transition-all duration-300 active:translate-y-0 active:scale-[0.98] disabled:pointer-events-none disabled:opacity-55',
        variants[variant],
        sizes[size],
        className,
      )}
      {...rest}
    >
      {shiny && (
        <span className="pointer-events-none absolute inset-y-0 left-0 w-1/3 -translate-x-[120%] bg-gradient-to-r from-transparent via-white/45 to-transparent group-hover:animate-shine" />
      )}
      {loading ? <Loader2 className="size-4 animate-spin" /> : Icon && <Icon className="size-4 shrink-0" />}
      {children && <span className="relative inline-flex items-center gap-2">{children}</span>}
    </button>
  )
}

/* ---------------------------------------------------------------- Inputs */
export function Field({ label, hint, error, className, children }) {
  return (
    <label className={cx('block', className)}>
      {label && <span className="field-label">{label}</span>}
      {children}
      {error ? <span className="mt-1 block text-xs text-rose-600">{error}</span> : hint && <span className="mt-1 block text-xs text-ink-400">{hint}</span>}
    </label>
  )
}

export function Input({ label, hint, error, className, prefix, suffix, inputClassName, ...rest }) {
  return (
    <Field label={label} hint={hint} error={error} className={className}>
      <div className="relative">
        {prefix && <span className="pointer-events-none absolute inset-y-0 left-3.5 flex items-center text-sm text-ink-400">{prefix}</span>}
        <input
          className={cx('field', prefix && 'pl-8', suffix && 'pr-12', error && 'border-rose-400', inputClassName)}
          onWheel={rest.type === 'number' ? (e) => e.currentTarget.blur() : undefined}
          {...rest}
        />
        {suffix && <span className="pointer-events-none absolute inset-y-0 right-3.5 flex items-center text-xs font-medium text-ink-400">{suffix}</span>}
      </div>
    </Field>
  )
}

export function Textarea({ label, hint, className, ...rest }) {
  return (
    <Field label={label} hint={hint} className={className}>
      <textarea className="field min-h-[96px] resize-y" {...rest} />
    </Field>
  )
}

export function Select({ label, hint, className, options = [], ...rest }) {
  return (
    <Field label={label} hint={hint} className={className}>
      <select className="field cursor-pointer appearance-none bg-[url('data:image/svg+xml;utf8,<svg xmlns=%22http://www.w3.org/2000/svg%22 width=%2212%22 height=%2212%22 viewBox=%220 0 24 24%22 fill=%22none%22 stroke=%22%237a6f5b%22 stroke-width=%222.5%22><path d=%22m6 9 6 6 6-6%22/></svg>')] bg-[length:12px] bg-[right_0.9rem_center] bg-no-repeat pr-9" {...rest}>
        {options.map((o) => (
          <option key={o.value} value={o.value}>
            {o.label}
          </option>
        ))}
      </select>
    </Field>
  )
}

export function Toggle({ checked, onChange, label, description }) {
  return (
    <button
      type="button"
      onClick={() => onChange(!checked)}
      className="flex w-full items-center justify-between gap-4 rounded-2xl border border-ink-100 bg-white/70 px-4 py-3 text-left transition hover:border-gold-300"
    >
      <span>
        <span className="block text-sm font-semibold text-ink-800">{label}</span>
        {description && <span className="mt-0.5 block text-xs text-ink-400">{description}</span>}
      </span>
      <span className={cx('relative h-6 w-11 shrink-0 rounded-full transition-colors duration-300', checked ? 'bg-gold-gradient' : 'bg-ink-200')}>
        <span className={cx('absolute top-0.5 size-5 rounded-full bg-white shadow-md transition-all duration-300', checked ? 'left-[22px]' : 'left-0.5')} />
      </span>
    </button>
  )
}

/** Pill-style segmented control. */
export function Segmented({ value, onChange, options, className }) {
  return (
    <div className={cx('inline-flex rounded-xl bg-ink-100/80 p-1', className)}>
      {options.map((o) => (
        <button
          key={o.value}
          type="button"
          onClick={() => onChange(o.value)}
          className={cx(
            'flex-1 rounded-lg px-3 py-1.5 text-xs font-semibold transition-all duration-200',
            value === o.value ? 'bg-white text-ink-900 shadow-sm' : 'text-ink-500 hover:text-ink-800',
          )}
        >
          {o.label}
        </button>
      ))}
    </div>
  )
}

/* ---------------------------------------------------------------- Display */
export function Card({ className, children, ...rest }) {
  return (
    <div className={cx('card', className)} {...rest}>
      {children}
    </div>
  )
}

export function SectionTitle({ icon: Icon, title, subtitle, action }) {
  return (
    <div className="mb-5 flex items-start justify-between gap-4">
      <div className="flex items-start gap-3">
        {Icon && (
          <span className="grid size-10 shrink-0 place-items-center rounded-xl bg-gold-50 text-gold-700 ring-1 ring-gold-200/70">
            <Icon className="size-5" />
          </span>
        )}
        <div>
          <h3 className="text-base font-bold text-ink-900">{title}</h3>
          {subtitle && <p className="mt-0.5 text-xs text-ink-400">{subtitle}</p>}
        </div>
      </div>
      {action}
    </div>
  )
}

const badgeTones = {
  PAID: 'bg-emerald-50 text-emerald-700 ring-emerald-200',
  PARTIAL: 'bg-amber-50 text-amber-700 ring-amber-200',
  UNPAID: 'bg-rose-50 text-rose-700 ring-rose-200',
  gold: 'bg-gold-50 text-gold-800 ring-gold-200',
  neutral: 'bg-ink-50 text-ink-600 ring-ink-200',
}
export function Badge({ tone = 'neutral', children, className }) {
  return (
    <span className={cx('inline-flex items-center gap-1 rounded-full px-2.5 py-0.5 text-[11px] font-bold tracking-wide ring-1', badgeTones[tone] || badgeTones.neutral, className)}>
      {children}
    </span>
  )
}

export function Spinner({ className }) {
  return <Loader2 className={cx('size-6 animate-spin text-gold-600', className)} />
}

export function PageLoader() {
  return (
    <div className="grid min-h-[50vh] place-items-center">
      <Spinner className="size-8" />
    </div>
  )
}

export function EmptyState({ icon: Icon, title, text, action }) {
  return (
    <div className="flex flex-col items-center justify-center px-6 py-16 text-center">
      <div className="mb-4 grid size-16 place-items-center rounded-2xl bg-gradient-to-br from-gold-50 to-gold-100 text-gold-600 ring-1 ring-gold-200">
        {Icon && <Icon className="size-7" />}
      </div>
      <h3 className="font-display text-2xl font-semibold text-ink-900">{title}</h3>
      {text && <p className="mt-1 max-w-sm text-sm text-ink-400">{text}</p>}
      {action && <div className="mt-5">{action}</div>}
    </div>
  )
}

export function PageHeader({ title, subtitle, actions }) {
  return (
    <div className="mb-7 flex flex-col gap-4 sm:flex-row sm:items-end sm:justify-between">
      <div className="animate-fade-up">
        <h1 className="font-display text-4xl font-semibold leading-none text-ink-950 sm:text-[42px]">{title}</h1>
        {subtitle && <p className="mt-2 text-sm text-ink-500">{subtitle}</p>}
      </div>
      {actions && <div className="flex flex-wrap items-center gap-2.5">{actions}</div>}
    </div>
  )
}

/* ---------------------------------------------------------------- Modal */
export function Modal({ open, onClose, title, children, footer, size = 'md' }) {
  useEffect(() => {
    if (!open) return
    const onKey = (e) => e.key === 'Escape' && onClose()
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [open, onClose])

  if (!open) return null
  const widths = { sm: 'max-w-md', md: 'max-w-lg', lg: 'max-w-2xl' }
  return (
    <div className="no-print fixed inset-0 z-50 flex items-end justify-center p-0 sm:items-center sm:p-4">
      <div className="absolute inset-0 bg-ink-950/50 backdrop-blur-sm" onClick={onClose} />
      <div className={cx('animate-fade-up relative w-full overflow-hidden rounded-t-3xl bg-white shadow-2xl sm:rounded-3xl', widths[size])}>
        <div className="flex items-center justify-between border-b border-ink-100 px-6 py-4">
          <h3 className="font-display text-2xl font-semibold">{title}</h3>
          <button onClick={onClose} className="grid size-9 place-items-center rounded-xl text-ink-400 transition hover:bg-ink-100 hover:text-ink-900">
            <X className="size-5" />
          </button>
        </div>
        <div className="max-h-[70vh] overflow-y-auto px-6 py-5">{children}</div>
        {footer && <div className="flex justify-end gap-2.5 border-t border-ink-100 bg-ink-50/50 px-6 py-4">{footer}</div>}
      </div>
    </div>
  )
}

export function ConfirmModal({ open, onClose, onConfirm, title, text, confirmText = 'Delete', loading }) {
  return (
    <Modal
      open={open}
      onClose={onClose}
      title={title}
      size="sm"
      footer={
        <>
          <Button variant="ghost" onClick={onClose}>Cancel</Button>
          <Button variant="danger" loading={loading} onClick={onConfirm}>{confirmText}</Button>
        </>
      }
    >
      <p className="text-sm text-ink-600">{text}</p>
    </Modal>
  )
}
