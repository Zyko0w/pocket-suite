import { describe, expect, it } from 'vitest'
import { counted, describe as text, newer, percent, points, stateOf } from './state'

const entry = (installed: string | null) => ({ id: 'mail', name: 'Pocket Mail', tagline: '', repo: '', installed })

describe('versions', () => {
  it('compare des nombres, pas du texte', () => {
    expect([newer('0.10.0', '0.9.9'), newer('0.3.1', '0.3.1'), newer('0.3.0', '0.3.1'), newer('1.0', '0.1.0'), newer('x.1.2', '0.0.1')]).toEqual([true, false, false, false, false])
  })
  it('choisit l’action à proposer', () => {
    const r = { version: '0.3.1', notes: '' }
    expect([stateOf(entry(null), r), stateOf(entry('0.3.0'), r), stateOf(entry('0.3.1'), r), stateOf(entry('0.3.0'))]).toEqual(['absent', 'update', 'ready', 'ready'])
  })
  it('décrit l’avancement', () => {
    const p = { id: 'mail', done: 2_202_010, total: 4_718_592, installing: false }
    expect([percent(p), text(p), text({ ...p, installing: true }), text({ ...p, done: 0 })]).toEqual([46, '2,1 sur 4,5\u00a0Mo', 'Installation…', 'Connexion…'])
    expect([percent({ ...p, total: 0 }), text({ ...p, total: 0 })]).toEqual([null, '2,1\u00a0Mo'])
  })
  it('accorde le compteur', () => {
    expect([counted(1), counted(1284)]).toEqual(['1 téléchargement', '1\u202f284 téléchargements'])
  })
  it('découpe les nouveautés', () => {
    expect(points('- Un\n\n- Deux\n* Trois')).toEqual(['Un', 'Deux', 'Trois'])
  })
})
