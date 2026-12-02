export default function AssetAvatar({ name, small = false }: { name: string; small?: boolean }) {
  const initials = name.trim().split(/\s+/).slice(0, 2).map(word => Array.from(word)[0]).join('').toLocaleUpperCase('es') || 'A'
  return <span aria-hidden="true" className={`flex shrink-0 items-center justify-center rounded-lg border border-emerald-100 bg-emerald-50 font-semibold text-emerald-700 ${small ? 'h-7 w-7 text-[10px]' : 'h-9 w-9 text-xs'}`}>{initials}</span>
}
