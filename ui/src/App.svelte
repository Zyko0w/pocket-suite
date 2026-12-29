<script lang="ts">
  import { listen } from '@tauri-apps/api/event'
  import { SvelteMap } from 'svelte/reactivity'
  import Card from './Card.svelte'
  import Icon from './lib/Icon.svelte'
  import Mark from './Mark.svelte'
  import { api, type Entry, type Progress, type Release } from './lib/api'
  import { stateOf } from './lib/state'

  let apps = $state.raw<Entry[]>([])
  const latest = new SvelteMap<string, Release>()
  const counts = new SvelteMap<string, number>()
  const progress = new SvelteMap<string, Progress>()
  const errors = new SvelteMap<string, string>()
  let offline = $state('')
  let checking = $state(false)
  let checked = $state('')
  let version = $state('')
  let self = $state<string | null>(null)
  let updating = $state(false)
  /** 'all', 'late' ou l'identifiant d'un logiciel. */
  let view = $state('all')

  const late = $derived(apps.filter((a) => stateOf(a, latest.get(a.id)) === 'update'))
  const installed = $derived(apps.filter((a) => a.installed).length)
  const busy = $derived(progress.size > 0)
  const one = $derived(apps.find((a) => a.id === view))
  const shown = $derived(one ? [one] : view === 'late' ? late : apps)
  const title = $derived(view === 'late' ? 'Mises à jour' : 'Logiciels')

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
    if (!offline) checked = new Date().toLocaleTimeString('fr', { hour: '2-digit', minute: '2-digit' })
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
  api.version().then((v) => { version = v }, () => {})
  api.selfUpdate().then((v) => { self = v }, () => {})
</script>

<svelte:window onfocus={() => { if (!busy) void reload() }} />

<aside>
  <div class="brand" title={version && `Pocket Launcher ${version}`}><Mark id="launcher" size={30} /><span class="label">Pocket<b>.</b>Launcher{#if version}<small>v{version}</small>{/if}</span></div>
  <nav aria-label="Sections">
    <div class="group eyebrow">Bibliothèque</div>
    <button type="button" class="item" title="Logiciels" aria-current={view === 'all' ? 'page' : undefined} onclick={() => { view = 'all' }}><Icon name="squaresFour" /><span class="label">Logiciels</span><span class="count">{apps.length}</span></button>
    <button type="button" class="item" title="Mises à jour" aria-current={view === 'late' ? 'page' : undefined} onclick={() => { view = 'late' }}><Icon name="arrowCircleUp" /><span class="label">Mises à jour</span><span class={['count', late.length && 'hot']}>{late.length}</span></button>
    <div class="group eyebrow">La suite</div>
    {#each apps as a (a.id)}
      {let s = $derived(stateOf(a, latest.get(a.id)))}
      <button type="button" class={['item', a.id]} title={a.name} aria-current={view === a.id ? 'page' : undefined} onclick={() => { view = a.id }}>
        <Mark id={a.id} size={18} /><span class="label">{a.name}</span>
        {#if progress.has(a.id)}<span class="spin"><Icon name="arrowClockwise" size={13} /></span>
        {:else if s !== 'absent'}<span class={['dot', s === 'ready' ? 'ok' : 'warn']}></span><span class="sr-only">{s === 'ready' ? 'à jour' : 'mise à jour disponible'}</span>{/if}
      </button>
    {/each}
  </nav>
  <div class="foot">
    <div class="figures">
      <div><span class="eyebrow">Installés</span><b>{installed}<small>/{apps.length}</small></b></div>
      <div><span class="eyebrow">À mettre à jour</span><b class={{ on: late.length > 0 }}>{late.length}</b></div>
    </div>
    <button type="button" class="status" title="Chercher des mises à jour" disabled={checking || busy} onclick={check}>
      <span class={['dot', offline ? 'bad' : checked && !checking && 'ok']}></span>
      <span class="label">{checking ? 'Vérification…' : offline ? 'Hors ligne' : checked ? `Vérifié à ${checked}` : 'Pas encore vérifié'}</span>
      <span class={{ spin: checking }}><Icon name="arrowClockwise" size={15} /></span>
    </button>
    <button type="button" class="status" title="Page du projet" onclick={() => api.page(null)}><Icon name="github" size={15} /><span class="label">Page du projet</span></button>
  </div>
</aside>

<main>
  {#if self}
    <p class="note"><Icon name="download" /> <span>Pocket Launcher {self} est disponible.</span>
      <button type="button" class="btn sm ghost" disabled={busy || updating} onclick={updateSelf}>{updating ? 'Mise à jour…' : 'Mettre à jour'}</button></p>
  {/if}
  {#if offline}<p class="note bad" role="alert"><Icon name="warning" /> <span>{offline}</span> <button type="button" class="btn sm ghost" disabled={checking} onclick={check}>Réessayer</button></p>{/if}

  {#if !one}
    <div class="head">
      <div>
        <p class="crumbs eyebrow"><span>/Bibliothèque</span><span>›</span><span>/{title}</span></p>
        <h1>{title}{#if shown.length}<span class="big">{shown.length}</span>{/if}</h1>
      </div>
      {#if late.length > 1 || (late.length && view === 'late')}<button type="button" class="btn primary" disabled={busy} onclick={installAll}><Icon name="download" /> Tout mettre à jour</button>{/if}
    </div>
  {/if}

  {#key view}
    <div class={{ list: !one && shown.length }}>
      {#each shown as a (a.id)}
        <Card app={a} full={!!one} release={latest.get(a.id)} count={counts.get(a.id)} work={progress.get(a.id)} error={errors.get(a.id)} locked={busy}
          onshow={(v) => { view = v ?? 'all' }} oninstall={() => void install(a.id)} oncancel={() => void api.cancel()} onlaunch={() => act(a.id, () => api.launch(a.id))} onpage={() => act(a.id, () => api.page(a.id))}
          onuninstall={() => act(a.id, () => api.uninstall(a.id))} />
      {:else}
        {#if view === 'late'}<div class="empty"><Icon name="checkCircle" size={34} /><h2>{offline ? 'Impossible de vérifier' : checking ? 'Vérification…' : 'Tout est à jour'}</h2>
          <p class="muted">{offline ? 'Réessayez une fois connecté à Internet.' : 'Les nouvelles versions apparaîtront ici.'}</p></div>{/if}
      {/each}
    </div>
  {/key}
</main>

<style>
  :global(#app) { display: grid; grid-template-columns: 232px minmax(0, 1fr); }
  aside { display: flex; flex-direction: column; min-height: 0; border-right: 1px solid var(--border); background: var(--surface); }
  .brand { display: flex; align-items: center; gap: 11px; height: 64px; padding: 0 18px; border-bottom: 1px solid var(--border); font: 400 14px/1 var(--display); letter-spacing: -0.02em; text-transform: uppercase; }
  .brand small { display: block; margin-top: 5px; color: var(--text-dim); font: 500 11px/1 var(--mono); letter-spacing: 0; text-transform: none; }
  .brand b { color: var(--accent-text); font-weight: 400; }
  nav { flex: 1; min-height: 0; padding: 10px; overflow-y: auto; }
  .group { padding: 14px 10px 6px; color: var(--text-dim); font-size: 10px; }
  .group:first-child { padding-top: 4px; }
  .item { position: relative; display: flex; align-items: center; gap: 10px; width: 100%; min-height: 36px; margin-bottom: 2px; padding: 0 10px; border: 0; border-radius: var(--radius); background: transparent; color: var(--text-muted); font-size: 13.5px; font-weight: 500; text-align: left; cursor: pointer; transition: color var(--duration) var(--ease), background var(--duration) var(--ease), padding var(--duration) var(--ease); }
  .item .label { flex: 1; min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
  .item:hover { color: var(--text); background: var(--surface-2); padding-left: 13px; }
  .item[aria-current] { color: var(--text); background: var(--accent-soft); }
  .item:hover > :global(.icon), .item[aria-current] > :global(.icon) { color: var(--accent-text); }
  .item[aria-current]::before { content: ''; position: absolute; left: -10px; top: 8px; bottom: 8px; width: 3px; border-radius: 0 3px 3px 0; background: var(--accent); }
  .count { min-width: 22px; padding: 0 7px; border-radius: 999px; background: var(--surface-3); color: var(--text-muted); font: 500 11px/19px var(--mono); text-align: center; }
  .count.hot, .item[aria-current] .count { background: var(--accent); color: #fff; }
  .spin { display: inline-flex; }
  .figures { display: grid; grid-template-columns: 1fr 1.5fr; border-top: 1px solid var(--border); }
  .figures div { display: grid; gap: 2px; padding: 10px 14px; }
  .figures div + div { border-left: 1px solid var(--border); }
  .figures .eyebrow { color: var(--text-dim); font-size: 9.5px; letter-spacing: 0.05em; white-space: nowrap; }
  .figures b { font: 600 15px/1.3 var(--mono); }
  .figures b.on { color: var(--accent-text); }
  .figures small { color: var(--text-dim); font-size: 12px; font-weight: 400; }
  .status { display: flex; align-items: center; gap: 10px; width: 100%; min-height: 40px; padding: 0 14px; border: 0; border-top: 1px solid var(--border); background: transparent; color: var(--text-muted); font-size: 12.5px; text-align: left; cursor: pointer; }
  .status .label { flex: 1; }
  .status:hover:not(:disabled) { background: var(--surface-2); color: var(--text); }
  .status:disabled { cursor: default; }
  aside button:focus-visible { outline-offset: -2px; }

  main { min-width: 0; min-height: 0; padding: 26px 28px; overflow-y: auto; }
  .head { display: flex; flex-wrap: wrap; align-items: flex-end; justify-content: space-between; gap: 16px 24px; margin-bottom: 22px; }
  h1 { margin-top: 8px; font: 400 36px/0.95 var(--display); letter-spacing: -0.03em; text-transform: uppercase; }
  .big { display: inline-block; margin-left: 12px; padding: 2px 9px; border: 1px solid var(--accent-line); border-radius: 999px; color: var(--accent-text); font: 500 14px/1.4 var(--mono); letter-spacing: 0; vertical-align: 9px; }
  .list { border: 1px solid var(--border); border-radius: var(--radius-lg); background: var(--surface); overflow: hidden; }
  .empty { display: grid; justify-items: center; gap: 6px; padding: 64px 20px; border: 1px dashed var(--border-strong); border-radius: var(--radius-lg); text-align: center; }
  .empty > :global(.icon) { color: var(--success); }
  .empty h2 { margin-top: 6px; font: 400 18px/1.2 var(--display); letter-spacing: -0.02em; text-transform: uppercase; }
  .note { display: flex; align-items: center; gap: 10px; margin-bottom: 18px; padding: 7px 8px 7px 14px; border: 1px solid var(--border); border-left: 3px solid var(--accent); border-radius: var(--radius); background: var(--surface); font-size: 13px; }
  .note span { flex: 1; }
  .note > :global(.icon) { color: var(--accent-text); }
  .note.bad { border-left-color: var(--danger); background: var(--danger-soft); }
  .note.bad > :global(.icon) { color: var(--danger); }

  /* Fenêtre étroite : la barre ne garde que les icônes. */
  @media (max-width: 760px) {
    :global(#app) { grid-template-columns: 60px minmax(0, 1fr); }
    aside .label, .group, .count, .item .dot, .item .spin, .figures { display: none; }
    .brand { justify-content: center; padding: 0; }
    .item, .item:hover { justify-content: center; padding: 0; }
    .status { justify-content: center; padding: 0; }
    .status > .dot { display: none; }
    main { padding: 20px 18px; }
    h1 { font-size: 28px; }
  }
</style>
