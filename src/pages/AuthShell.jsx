import { Gem, LayoutTemplate, ShieldCheck, Zap } from 'lucide-react'
import { Logo } from '../components/Layout'

/** Split-screen luxury layout shared by login & signup. */
export default function AuthShell({ title, subtitle, children }) {
  return (
    <div className="grid min-h-screen lg:grid-cols-[1.05fr_1fr]">
      {/* Showcase panel */}
      <div className="relative hidden overflow-hidden bg-ink-950 lg:block">
        <div className="absolute inset-0 bg-[radial-gradient(circle_at_30%_20%,rgb(212_160_23/0.35),transparent_45%),radial-gradient(circle_at_80%_90%,rgb(212_160_23/0.18),transparent_50%)]" />
        <div className="absolute inset-0 opacity-[0.07] [background-image:linear-gradient(rgb(255_255_255)_1px,transparent_1px),linear-gradient(90deg,rgb(255_255_255)_1px,transparent_1px)] [background-size:48px_48px]" />

        <div className="relative flex h-full flex-col justify-between p-12">
          <Logo />

          <div>
            <div className="animate-float relative mx-auto mb-12 w-fit">
              <div className="absolute inset-0 rounded-full bg-gold-500/30 blur-3xl" />
              <div className="relative grid size-44 place-items-center rounded-[2.5rem] border border-gold-300/30 bg-gradient-to-br from-gold-300/20 to-gold-700/10 backdrop-blur-xl">
                <Gem className="size-20 text-gold-300" strokeWidth={1.2} />
              </div>
            </div>
            <h2 className="font-display text-5xl leading-[1.05] font-semibold text-white">
              Billing as precious <br />as your <span className="text-gold-gradient italic">jewellery.</span>
            </h2>
            <p className="mt-4 max-w-md text-white/50">
              GST-ready invoices, live gold &amp; silver rates, making charges, old gold exchange and beautiful
              printable bills — built for every jewellery shop.
            </p>
          </div>

          <div className="grid grid-cols-3 gap-3">
            {[
              { icon: Zap, t: 'Bill in 30s', d: 'Auto rate & GST' },
              { icon: ShieldCheck, t: 'Secure', d: 'Your data, private' },
              { icon: LayoutTemplate, t: '4 Templates', d: 'Print or share' },
            ].map(({ icon: Icon, t, d }) => (
              <div key={t} className="rounded-2xl border border-white/10 bg-white/5 p-4 backdrop-blur">
                <Icon className="mb-2 size-5 text-gold-300" />
                <div className="text-sm font-semibold text-white">{t}</div>
                <div className="text-xs text-white/40">{d}</div>
              </div>
            ))}
          </div>
        </div>
      </div>

      {/* Form panel */}
      <div className="flex items-center justify-center px-5 py-10 sm:px-10">
        <div className="animate-fade-up w-full max-w-md">
          <div className="mb-8 lg:hidden">
            <Logo light={false} />
          </div>
          <h1 className="font-display text-5xl font-semibold text-ink-950">{title}</h1>
          <p className="mt-2 mb-8 text-ink-500">{subtitle}</p>
          {children}
        </div>
      </div>
    </div>
  )
}
