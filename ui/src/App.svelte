<script lang="ts">
  import { listen } from '@tauri-apps/api/event'
  import { SvelteMap } from 'svelte/reactivity'
  import Card from './Card.svelte'
  import Icon from './lib/Icon.svelte'
  import Mark from './Mark.svelte'
  import { api, type Entry, type Progress, type Release } from './lib/api'
  import { stateOf } from './lib/tools'

  let apps = $state.raw<Entry[]>([])
  const latest = new SvelteMap<string, Release>()
  const counts = new SvelteMap<string, number>()
  const progress = new SvelteMap<string, Progress>()
  const errors = new SvelteMap<string, string>()
  let offline = $state('')
  let checking = $state(false)
  let self = $state<string | null>(null)
  let updating = $state(false)

  const late = $derived(apps.filter((a) => stateOf(a, latest.get(a.id)) === 'update'))
  const busy = $derived(progress.size > 0)

  /** L'état local vient du registre : relu à chaque retour sur la fenêtre, après une désinstallation par exemple. */
  async function reload (): Promise<void> { apps = await api.apps() }
  async function check (): Promise<void> {
    if (checking) return
    checking = true
    offline = ''
    await reload()
    await Promise.all(apps.map(async (a) => {
      try { latest.set(a.id, await api.latest(a.id)) } catch (e) { offline = String(e) }
    }))
    checking = false
    // Simple information : son absence ne se signale pas.
    for (const a of apps) if (!counts.has(a.id)) api.downloads(a.id).then((n) => { counts.set(a.id, n) }, () => {})
  }
  async function install (id: string): Promise<boolean> {
    if (progress.has(id)) return false
    errors.delete(id)
    progress.set(id, { id, done: 0, total: 0, installing: false })
    let ok = true
    // Message vide : annulé, rien à signaler.
    try { await api.install(id) } catch (e) { ok = false; if (e) errors.set(id, String(e)) }
    progress.delete(id)
    await reload()
    return ok
  }
  async function installAll (): Promise<void> {
    // La liste change pendant les mises à jour : on suit celle du départ.
    for (const id of late.map((a) => a.id)) if (!await install(id) && !errors.has(id)) return
  }
  async function act (id: string, f: () => Promise<unknown>): Promise<void> {
    errors.delete(id)
    try { await f() } catch (e) { errors.set(id, String(e)) }
  }
  async function updateSelf (): Promise<void> {
    updating = true
    try { await api.installSelf() } catch (e) { offline = String(e) }
    updating = false
  }

  void listen<Progress>('progress', (e) => { if (progress.has(e.payload.id)) progress.set(e.payload.id, e.payload) })
  void check()
  api.selfUpdate().then((v) => { self = v }, () => {})
</script>

<svelte:window onfocus={() => { if (!busy) void reload() }} />

<header>
  <div class="brand"><Mark id="tools" size={30} /><span>Pocket<b>.</b>Launcher</span></div>
  {#if late.length > 1}<button type="button" class="btn sm primary" disabled={busy} onclick={installAll}><Icon name="download" /> Tout mettre à jour</button>{/if}
  <button type="button" class="icon-btn" title="Chercher des mises à jour" aria-label="Chercher des mises à jour" disabled={checking || busy} onclick={check}><span class={{ spin: checking }}><Icon name="arrowClockwise" size={18} /></span></button>
  <button type="button" class="icon-btn" title="Page du projet" aria-label="Page du projet" onclick={() => api.page(null)}><Icon name="github" size={18} /></button>
</header>

<main>
  {#if self}
    <p class="note"><Icon name="download" /> <span>Pocket Launcher {self} est disponible.</span>
      <button type="button" class="btn sm ghost" disabled={busy || updating} onclick={updateSelf}>{updating ? 'Mise à jour…' : 'Mettre à jour'}</button></p>
  {/if}
  {#if offline}<p class="note bad" role="alert"><Icon name="warning" /> <span>{offline}</span> <button type="button" class="btn sm ghost" disabled={checking} onclick={check}>Réessayer</button></p>{/if}
  {#each apps as a (a.id)}
    <Card app={a} release={latest.get(a.id)} count={counts.get(a.id)} work={progress.get(a.id)} error={errors.get(a.id)} locked={busy}
      oninstall={() => void install(a.id)} oncancel={() => void api.cancel()} onlaunch={() => act(a.id, () => api.launch(a.id))} onpage={() => act(a.id, () => api.page(a.id))}
      onuninstall={() => act(a.id, () => api.uninstall(a.id))} />
  {/each}
</main>

<style>
  header { display: flex; align-items: center; gap: 6px; height: 64px; padding: 0 16px 0 20px; border-bottom: 1px solid var(--border); background: var(--surface); }
  .brand { display: flex; align-items: center; gap: 11px; margin-right: auto; font: 400 15px/1 var(--display); letter-spacing: -0.02em; text-transform: uppercase; }
  .brand b { color: var(--accent-text); font-weight: 400; }
  .spin { display: inline-flex; }
  main { display: grid; align-content: start; gap: 14px; height: calc(100% - 64px); padding: 20px; overflow-y: auto; }
  .note { display: flex; align-items: center; gap: 10px; padding: 7px 8px 7px 14px; border: 1px solid var(--border); border-left: 3px solid var(--accent); border-radius: var(--radius); background: var(--surface); font-size: 13px; }
  .note span { flex: 1; }
  .note > :global(.icon) { color: var(--accent-text); }
  .note.bad { border-left-color: var(--danger); background: var(--danger-soft); }
  .note.bad > :global(.icon) { color: var(--danger); }
</style>
