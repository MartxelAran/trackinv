import { useId, useRef, useState } from 'react'
import type { KeyboardEvent } from 'react'
import { CalendarDays, ChevronDown, ChevronLeft, ChevronRight } from 'lucide-react'
import { localToday } from '../utils/dates'

const monthFormat = new Intl.DateTimeFormat('es', { month: 'long', year: 'numeric', timeZone: 'UTC' })
const shortMonthFormat = new Intl.DateTimeFormat('es', { month: 'short', timeZone: 'UTC' })
const dateFormat = new Intl.DateTimeFormat('es', { dateStyle: 'full', timeZone: 'UTC' })
const weekdays = ['L', 'M', 'X', 'J', 'V', 'S', 'D']
const months = Array.from({ length: 12 }, (_, index) => String(index + 1).padStart(2, '0'))
const monthPattern = /^(?!0000)\d{4}-(0[1-9]|1[0-2])$/
const monthInput = document.createElement('input')
monthInput.type = 'month'
const hasNativeMonthInput = monthInput.type === 'month'

function monthDate(month: string) {
  return new Date(`${month}-01T00:00:00Z`)
}

function shiftMonth(month: string, count: number) {
  const date = monthDate(month)
  date.setUTCMonth(date.getUTCMonth() + count)
  const year = date.getUTCFullYear()
  return year >= 1 && year <= 9999 ? date.toISOString().slice(0, 7) : ''
}

type Props = {
  label: string
  labelClassName?: string
  className?: string
  type?: 'date' | 'month'
  value: string
  onChange: (value: string) => void
  min?: string
  max?: string
  required?: boolean
}

export default function CalendarField({
  label, labelClassName, className, type = 'date', value, onChange, min, max, required,
}: Props) {
  const id = useId()
  const panel = useRef<HTMLDivElement>(null)
  const today = localToday()
  const [month, setMonth] = useState(today.slice(0, 7))
  const [pickMonth, setPickMonth] = useState(type === 'month')
  const [focused, setFocused] = useState('')
  const year = month.slice(0, 4)
  const currentValue = type === 'month' ? today.slice(0, 7) : today
  const firstAllowedMonth = type === 'date' ? min?.slice(0, -3) : min
  const lastAllowedMonth = type === 'date' ? max?.slice(0, -3) : max
  const isAllowed = (date: string) => (!min || date >= min) && (!max || date <= max)
  const isMonthAllowed = (candidate: string) =>
    (!firstAllowedMonth || candidate >= firstAllowedMonth) && (!lastAllowedMonth || candidate <= lastAllowedMonth)

  const firstDay = monthDate(month)
  const offset = (firstDay.getUTCDay() + 6) % 7
  const lastDay = monthDate(month)
  lastDay.setUTCMonth(lastDay.getUTCMonth() + 1, 0)
  const dayCount = lastDay.getUTCDate()
  const choices = pickMonth
    ? months.map(number => `${year}-${number}`)
    : Array.from({ length: dayCount }, (_, index) => `${month}-${String(index + 1).padStart(2, '0')}`)
  const allowed = choices.filter(pickMonth ? isMonthAllowed : isAllowed)
  const tabStop = [focused, pickMonth ? value.slice(0, 7) : value, pickMonth ? today.slice(0, 7) : today]
    .find(candidate => allowed.includes(candidate)) ?? allowed[0]
  const previous = shiftMonth(pickMonth ? `${year}-01` : month, pickMonth ? -12 : -1)
  const next = shiftMonth(pickMonth ? `${year}-01` : month, pickMonth ? 12 : 1)

  function resetView() {
    const valueMonth = type === 'date' ? value.slice(0, -3) : value
    let initial = monthPattern.test(valueMonth) ? valueMonth : today.slice(0, 7)
    if (firstAllowedMonth && monthPattern.test(firstAllowedMonth) && initial < firstAllowedMonth) initial = firstAllowedMonth
    if (lastAllowedMonth && monthPattern.test(lastAllowedMonth) && initial > lastAllowedMonth) initial = lastAllowedMonth
    setMonth(initial)
    setPickMonth(type === 'month')
    setFocused('')
  }

  function choose(date: string) {
    onChange(date)
    panel.current?.hidePopover()
  }

  function moveFocus(event: KeyboardEvent<HTMLButtonElement>, index: number) {
    const columnCount = pickMonth ? 3 : 7
    const directions: Record<string, number> = {
      ArrowLeft: -1, ArrowRight: 1, ArrowUp: -columnCount, ArrowDown: columnCount,
    }
    const direction = directions[event.key]
    if (!direction) return
    event.preventDefault()
    const target = choices[index + direction]
    if (allowed.includes(target)) {
      panel.current?.querySelector<HTMLButtonElement>(`[data-date="${target}"]`)?.focus()
    }
  }

  return (
    <div className={labelClassName}>
      <label htmlFor={id}>{label}</label>
      <div className="calendar-field">
        <input id={id} type={type} value={value} min={min} max={max} required={required}
          readOnly={type === 'month' && !hasNativeMonthInput && 'showPopover' in HTMLElement.prototype}
          className={className} onChange={event => onChange(event.target.value)} />
        <button type="button" className="calendar-trigger" popoverTarget={`${id}-picker`}
          aria-label={`Abrir calendario: ${label}`} aria-haspopup="dialog" onClick={resetView}>
          <CalendarDays size={17} aria-hidden="true" />
        </button>
        <div ref={panel} id={`${id}-picker`} className="calendar-picker" popover="auto"
          role="dialog" aria-label={label} onToggle={event => {
            if (event.newState === 'open') {
              const focusTarget = panel.current?.querySelector<HTMLButtonElement>('[data-date][tabindex="0"]')
                ?? panel.current?.querySelector<HTMLButtonElement>('button.calendar-heading')
              focusTarget?.focus({ preventScroll: true })
            }
          }}>
          <div className="calendar-navigation">
            <button type="button" aria-label={pickMonth ? 'Año anterior' : 'Mes anterior'}
              disabled={!previous || (pickMonth ? Boolean(min && previous.slice(0, 4) < min.slice(0, 4)) : !isMonthAllowed(previous))}
              onClick={() => setMonth(previous)}><ChevronLeft size={17} aria-hidden="true" /></button>
            {type === 'month' ? <span className="calendar-heading" aria-live="polite">{year}</span> :
              <button type="button" className="calendar-heading" onClick={event => {
                if (pickMonth && firstAllowedMonth && monthPattern.test(firstAllowedMonth) && month < firstAllowedMonth) {
                  setMonth(firstAllowedMonth)
                }
                setPickMonth(!pickMonth)
                event.currentTarget.focus()
              }} aria-live="polite" aria-label={pickMonth ? `${year}, mostrar días` : `${monthFormat.format(firstDay)}, elegir mes y año`}>
                <span>{pickMonth ? year : monthFormat.format(firstDay)}</span>
                <ChevronDown size={14} aria-hidden="true" />
              </button>}
            <button type="button" aria-label={pickMonth ? 'Año siguiente' : 'Mes siguiente'}
              disabled={!next || (pickMonth ? Boolean(max && next.slice(0, 4) > max.slice(0, 4)) : !isMonthAllowed(next))}
              onClick={() => setMonth(next)}><ChevronRight size={17} aria-hidden="true" /></button>
          </div>
          <div className={pickMonth ? 'calendar-months' : 'calendar-days'}>
            {!pickMonth && weekdays.map(day => <span className="calendar-weekday" key={day} aria-hidden="true">{day}</span>)}
            {choices.map((date, index) => (
              <button key={date} type="button" data-date={date} data-today={date === currentValue || undefined}
                aria-label={pickMonth ? monthFormat.format(monthDate(date)) : dateFormat.format(new Date(`${date}T00:00:00Z`))}
                aria-pressed={date === (pickMonth ? value.slice(0, 7) : value)}
                disabled={!allowed.includes(date)} tabIndex={date === tabStop ? 0 : -1}
                style={!pickMonth && index === 0 ? { gridColumnStart: offset + 1 } : undefined}
                onFocus={() => setFocused(date)} onKeyDown={event => moveFocus(event, index)}
                onClick={() => {
                  if (pickMonth && type === 'date') {
                    setMonth(date)
                    setPickMonth(false)
                    panel.current?.querySelector<HTMLButtonElement>('button.calendar-heading')?.focus()
                  } else {
                    choose(date)
                  }
                }}>
                {pickMonth ? shortMonthFormat.format(monthDate(date)) : index + 1}
              </button>
            ))}
          </div>
          <div className="calendar-footer">
            {!required && <button type="button" disabled={!value} onClick={() => choose('')}>Borrar</button>}
            <button type="button" disabled={!isAllowed(currentValue)} onClick={() => choose(currentValue)}>
              {type === 'month' ? 'Este mes' : 'Hoy'}
            </button>
          </div>
        </div>
      </div>
    </div>
  )
}
