import { useLayoutEffect, useRef, useState } from 'react'

/**
 * Shrinks fixed-width content (the 794px A4 bill) to fit small screens.
 * Print and PDF export remove the scaling (see index.css and lib/share.js).
 */
export default function FitToWidth({ width = 794, children }) {
  const outer = useRef(null)
  const inner = useRef(null)
  const [box, setBox] = useState({ scale: 1, height: null, offset: 0 })

  useLayoutEffect(() => {
    const measure = () => {
      if (!outer.current || !inner.current) return
      const avail = outer.current.clientWidth
      const scale = Math.min(1, avail / width)
      setBox({
        scale,
        height: inner.current.offsetHeight * scale,
        offset: Math.max(0, (avail - width * scale) / 2),
      })
    }
    const ro = new ResizeObserver(measure)
    ro.observe(outer.current)
    ro.observe(inner.current)
    return () => ro.disconnect()
  }, [width])

  return (
    <div ref={outer} className="fit-outer w-full" style={{ height: box.height ?? undefined }}>
      <div
        ref={inner}
        className="fit-inner origin-top-left"
        style={{ width, transform: `scale(${box.scale})`, marginLeft: box.offset }}
      >
        {children}
      </div>
    </div>
  )
}
