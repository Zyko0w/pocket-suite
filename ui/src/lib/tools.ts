import type { Entry, Progress, Release } from './api'

const parts = (v: string): number[] => v.split('.').map(Number)

/** Même règle que le cœur : trois nombres, comparés un à un. */
export function newer (candidate: string, current: string): boolean {
  const [a, b] = [parts(candidate), parts(current)]
  if (a.length !== 3 || b.length !== 3 || [...a, ...b].some((n) => !Number.isInteger(n))) return false
  const i = a.findIndex((n, k) => n !== b[k])
  return i >= 0 && (a[i] ?? 0) > (b[i] ?? 0)
}

export type State = 'absent' | 'update' | 'ready'
export function stateOf (e: Entry, r?: Release): State {
  if (!e.installed) return 'absent'
  return r && newer(r.version, e.installed) ? 'update' : 'ready'
}

const size = (bytes: number): string => (bytes / 1_048_576).toLocaleString('fr', { minimumFractionDigits: 1, maximumFractionDigits: 1 })

/** Avancement en pour cent, ou `null` si la taille est inconnue. */
export const percent = (p: Progress): number | null => p.total ? Math.min(100, Math.floor(p.done / p.total * 100)) : null
export function describe (p: Progress): string {
  if (p.installing) return 'Installation…'
  if (!p.done) return 'Connexion…'
  return p.total ? `${size(p.done)} sur ${size(p.total)}\u00a0Mo` : `${size(p.done)}\u00a0Mo`
}

export const counted = (n: number): string => `${n.toLocaleString('fr')} téléchargement${n > 1 ? 's' : ''}`

/** Les nouveautés sont des listes simples : une ligne par point. */
export const points = (notes: string): string[] =>
  notes.split('\n').map((l) => l.replace(/^\s*[-*]\s*/, '').trim()).filter(Boolean)
