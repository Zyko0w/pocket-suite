import { invoke } from '@tauri-apps/api/core'

export interface Entry { id: string, name: string, tagline: string, repo: string, installed: string | null }
export interface Release { version: string, notes: string }
/** Octets reçus et attendus (0 : taille inconnue), puis installation proprement dite. */
export interface Progress { id: string, done: number, total: number, installing: boolean }

export const api = {
  apps: () => invoke<Entry[]>('apps'),
  latest: (id: string) => invoke<Release>('latest', { id }),
  downloads: (id: string) => invoke<number>('downloads', { id }),
  install: (id: string) => invoke<string>('install', { id }),
  cancel: () => invoke('cancel'),
  launch: (id: string) => invoke('launch', { id }),
  uninstall: (id: string) => invoke('uninstall', { id }),
  page: (id: string | null) => invoke('page', { id }),
  version: () => invoke<string>('version'),
  selfUpdate: () => invoke<string | null>('self_update'),
  installSelf: () => invoke('install_self')
}
