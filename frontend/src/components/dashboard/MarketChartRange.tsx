import { useEffect, useRef } from 'react'
import type { ReactNode } from 'react'

type Selection = { pointerId: number; left: number; width: number; startX: number; startIndex: number; endIndex: number; x: number }

/** Keep the drag preview outside Recharts: moving the pointer must not redraw the price history. */
export default function MarketChartRange({ points, descriptionId, onSelect, onReset, children }: {
  points: { date: string }[]
  descriptionId: string
  onSelect: (from: string, to: string) => void
  onReset: () => void
  children: ReactNode
}) {
  const root = useRef<HTMLDivElement>(null)
  const preview = useRef<HTMLDivElement>(null)
  const selection = useRef<Selection | null>(null)
  const frame = useRef<number | null>(null)
  const removeGestureListeners = useRef<(() => void) | null>(null)

  function clear() {
    selection.current = null
    removeGestureListeners.current?.()
    removeGestureListeners.current = null
    if (frame.current !== null) cancelAnimationFrame(frame.current)
    frame.current = null
    if (preview.current) preview.current.hidden = true
    root.current?.removeAttribute('data-selecting')
  }

  useEffect(() => {
    window.addEventListener('blur', clear)
    return () => { window.removeEventListener('blur', clear); clear() }
  }, [])

  function move(event: globalThis.PointerEvent) {
    const current = selection.current
    if (!current || event.pointerId !== current.pointerId) return
    event.stopPropagation()
    current.x = Math.max(0, Math.min(current.width, event.clientX - current.left))
    current.endIndex = Math.round(current.x / current.width * (points.length - 1))
    if (frame.current !== null) return
    frame.current = requestAnimationFrame(() => {
      frame.current = null
      if (!preview.current || !selection.current) return
      preview.current.style.transform = `translateX(${Math.min(current.startX, current.x)}px)`
      preview.current.style.width = `${Math.abs(current.x - current.startX)}px`
    })
  }

  return <div ref={root} aria-label="Gráfico del producto: seleccionar rango" aria-describedby={descriptionId} tabIndex={0}
    onDoubleClickCapture={event => {
      if (event.button !== 0) return
      event.preventDefault(); event.stopPropagation()
      clear()
      onReset()
    }}
    onPointerDownCapture={event => {
      if (event.pointerType !== 'mouse' || event.button !== 0 || points.length < 2) return
      const bounds = event.currentTarget.querySelector('.recharts-cartesian-grid')?.getBoundingClientRect()
      if (!bounds || !bounds.width || event.clientX < bounds.left || event.clientX > bounds.right || event.clientY < bounds.top || event.clientY > bounds.bottom) return
      event.preventDefault(); event.stopPropagation()
      event.currentTarget.focus({ preventScroll: true })
      const container = event.currentTarget.getBoundingClientRect()
      const x = event.clientX - bounds.left
      const index = Math.round(x / bounds.width * (points.length - 1))
      selection.current = { pointerId: event.pointerId, left: bounds.left, width: bounds.width, startX: x, startIndex: index, endIndex: index, x }

      event.currentTarget.dataset.selecting = 'true'
      if (preview.current) {
        preview.current.hidden = false
        preview.current.style.cssText = `left:${bounds.left - container.left}px;top:${bounds.top - container.top}px;height:${bounds.height}px;width:0;transform:translateX(${x}px)`
      }
      const finish = (up: globalThis.PointerEvent) => {
        const current = selection.current
        if (!current || up.pointerId !== current.pointerId) return
        move(up)
        const from = Math.min(current.startIndex, current.endIndex)
        const to = Math.max(current.startIndex, current.endIndex)
        const shouldZoom = Math.abs(current.x - current.startX) >= 6 && from !== to
        clear()
        if (shouldZoom) onSelect(points[from].date, points[to].date)
      }
      const blockMouseMove = (mouse: MouseEvent) => mouse.stopPropagation()
      document.addEventListener('pointermove', move, true)
      document.addEventListener('pointerup', finish, true)
      document.addEventListener('pointercancel', clear, true)
      document.addEventListener('mousemove', blockMouseMove, true)
      removeGestureListeners.current = () => {
        document.removeEventListener('pointermove', move, true)
        document.removeEventListener('pointerup', finish, true)
        document.removeEventListener('pointercancel', clear, true)
        document.removeEventListener('mousemove', blockMouseMove, true)
      }
    }}
    onBlur={event => { if (!event.currentTarget.contains(event.relatedTarget)) clear() }}
    onKeyDown={event => { if (event.key === 'Escape' && selection.current) { event.preventDefault(); event.stopPropagation(); clear() } }}
    onMouseDownCapture={event => { if (selection.current) event.stopPropagation() }}
    onMouseMoveCapture={event => { if (selection.current) event.stopPropagation() }}
    onMouseUpCapture={event => { if (event.currentTarget.hasAttribute('data-selecting')) event.stopPropagation() }}
    className="market-chart-range relative h-80 w-full cursor-crosshair select-none sm:h-96">
    {children}
    <div ref={preview} hidden aria-hidden="true" className="market-chart-selection pointer-events-none absolute z-10 border-x border-emerald-500/60 bg-emerald-500/15" />
  </div>
}
