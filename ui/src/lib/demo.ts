// Données fictives pour développer l'interface dans un navigateur. Exclu de l'application.
import { emit } from '@tauri-apps/api/event'
import { mockIPC, mockWindows } from '@tauri-apps/api/mocks'
import type { Entry, Release } from './api'

const wait = (ms: number): Promise<void> => new Promise((resolve) => { setTimeout(resolve, ms) })

export function installDemo (): void {
  mockWindows('main')
  const q = new URLSearchParams(location.search)
  const apps: Entry[] = [
    { id: 'mail', name: 'Pocket Mail', tagline: 'Toutes vos boîtes mail au même endroit, léger et privé.', repo: 'Zyko0w/pocketmail', installed: q.has('vide') ? null : '0.3.0' },
    { id: 'torrent', name: 'Pocket Torrent', tagline: 'Torrents et liens directs, avec VPN intégré.', repo: 'Zyko0w/pocket-torrent', installed: q.has('complet') ? '0.6.1' : null },
    { id: 'calendar', name: 'Pocket Calendar', tagline: 'Agenda et alarmes, sur PC et téléphone.', repo: 'Zyko0w/pocket-calendar', installed: q.has('complet') ? '1.0.0' : null }
  ]
  const latest: Record<string, Release> = {
    mail: { version: '0.3.1', notes: '- Audit de sécurité : sept défauts corrigés.\n- Mises à jour mieux protégées.' },
    torrent: { version: '0.6.1', notes: '- Le code et les versions sont réunis dans un seul dépôt.' },
    calendar: { version: '1.0.0', notes: '- Première version publiée, pour Windows et Android.' }
  }
  let stopped = false
  mockIPC(async (cmd, args) => {
    const { id } = (args ?? {}) as { id: string }
    const app = apps.find((a) => a.id === id)
    if (cmd === 'apps') return structuredClone(apps)
    if (cmd === 'latest') { await wait(150); if (q.has('horsligne')) throw 'Connexion à GitHub impossible. Vérifiez votre accès à Internet.'; return latest[id] }
    if (cmd === 'downloads') { if (q.has('horsligne')) throw 'non'; return id === 'mail' ? 18 : 130 }
    if (cmd === 'install' && app) {
      const total = 4_718_592
      for (let i = 1; i <= 40; i++) {
        if (stopped) { stopped = false; throw '' }
        await emit('progress', { id, done: total * i / 40, total, installing: false })
        await wait(50)
      }
      await emit('progress', { id, done: total, total, installing: true })
      if (q.has('ouvert')) throw `${app.name} est ouvert. Fermez-le d'abord : clic droit sur son icône près de l'horloge, puis Quitter.`
      await wait(600)
      app.installed = latest[id]?.version ?? null
      return app.installed
    }
    if (cmd === 'cancel') { stopped = true; return null }
    if (cmd === 'version') return '0.3.0'
    if (cmd === 'self_update') return q.has('maj') ? '0.2.0' : null
    return null
  }, { shouldMockEvents: true })
}
