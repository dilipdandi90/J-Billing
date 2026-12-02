import { createContext, useCallback, useContext, useState } from 'react'
import { CheckCircle2, AlertTriangle, Info, X } from 'lucide-react'

const ToastContext = createContext(null)
let seq = 0

export function ToastProvider({ children }) {
  const [toasts, setToasts] = useState([])

  const dismiss = useCallback((id) => setToasts((t) => t.filter((x) => x.id !== id)), [])

  const push = useCallback(
    (type, message) => {
      const id = ++seq
      setToasts((t) => [...t, { id, type, message }])
      setTimeout(() => dismiss(id), 3800)
    },
    [dismiss],
  )

  const toast = {
    success: (m) => push('success', m),
    error: (m) => push('error', m),
    info: (m) => push('info', m),
  }

  const icons = {
    success: <CheckCircle2 className="size-5 text-emerald-400" />,
    error: <AlertTriangle className="size-5 text-rose-400" />,
    info: <Info className="size-5 text-gold-300" />,
  }

  return (
    <ToastContext.Provider value={toast}>
      {children}
      <div className="no-print fixed bottom-5 right-5 z-[100] flex w-[min(380px,calc(100vw-2.5rem))] flex-col gap-2.5">
        {toasts.map((t) => (
          <div
            key={t.id}
            className="animate-fade-up flex items-start gap-3 rounded-2xl border border-white/10 bg-ink-900/95 px-4 py-3.5 text-sm text-white shadow-2xl backdrop-blur-xl"
          >
            {icons[t.type]}
            <p className="flex-1 leading-snug">{t.message}</p>
            <button onClick={() => dismiss(t.id)} className="text-white/40 transition hover:text-white">
              <X className="size-4" />
            </button>
          </div>
        ))}
      </div>
    </ToastContext.Provider>
  )
}

// eslint-disable-next-line react-refresh/only-export-components
export const useToast = () => useContext(ToastContext)
