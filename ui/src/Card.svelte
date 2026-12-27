<script lang="ts">
  import Icon from './lib/Icon.svelte'
  import Mark from './Mark.svelte'
  import type { Entry, Progress, Release } from './lib/api'
  import { counted, describe, percent, points, stateOf } from './lib/tools'

  let { app, release, count, work, error, locked, oninstall, oncancel, onlaunch, onuninstall, onpage }: {
    app: Entry, release: Release | undefined, count: number | undefined, work: Progress | undefined, error: string | undefined, locked: boolean
    oninstall: () => void, oncancel: () => void, onlaunch: () => void, onuninstall: () => void, onpage: () => void
  } = $props()

  const state = $derived(stateOf(app, release))
  const done = $derived(work ? percent(work) : null)
  const news = $derived(points(release?.notes ?? ''))
</script>

<article class={app.id}>
  <div class="top">
    <Mark id={app.id} />
    <div class="what">
      <h2>{app.name}</h2>
      <p class="muted">{app.tagline}</p>
      <p class="version mono">
        {#if state === 'update'}<span>{app.installed} → <b>{release?.version}</b></span>
        {:else if app.installed}<span class="dot ok"></span><span>{app.installed}</span>{#if release}<span>à jour</span>{/if}
        {:else if release}<span>Version {release.version}</span>{:else}&nbsp;{/if}
        {#if count}<span>{counted(count)}</span>{/if}
      </p>
    </div>
    <div class="acts">
      {#if state !== 'absent'}<button type="button" class={['btn', state === 'ready' ? 'primary' : 'ghost']} disabled={!!work} onclick={onlaunch}><Icon name="play" /> Ouvrir</button>{/if}
      {#if state !== 'ready'}<button type="button" class="btn primary" disabled={locked || !release} onclick={oninstall}><Icon name="download" /> {state === 'update' ? 'Mettre à jour' : 'Installer'}</button>{/if}
    </div>
  </div>

  {#if work}
    <div class="work">
      <div class="line">
        <span>{describe(work)}</span>
        {#if !work.installing}
          {#if done !== null && work.done}<b class="mono">{done}&nbsp;%</b>{/if}
          <button type="button" onclick={oncancel}>Annuler</button>
        {/if}
      </div>
      <div class={['bar', (work.installing || !work.done || done === null) && 'loop']} role="progressbar" aria-label="{describe(work)} {app.name}" aria-valuemin="0" aria-valuemax="100" aria-valuenow={work.installing ? undefined : done ?? undefined}><i style:width="{done ?? 0}%"></i></div>
    </div>
  {/if}
  {#if error}<p class="error" role="alert"><Icon name="warning" /> <span class="selectable">{error}</span></p>{/if}

  <div class="more">
    {#if news.length}
      <details open={state === 'update'}><summary><Icon name="caretDown" size={12} /> Nouveautés de la {release?.version}</summary>
        <ul>{#each news as n (n)}<li>{n}</li>{/each}</ul></details>
    {/if}
    <span class="links">
      <button type="button" onclick={onpage}>GitHub</button>
      {#if app.installed}<button type="button" disabled={!!work} onclick={onuninstall}>Désinstaller</button>{/if}
    </span>
  </div>
</article>

<style>
  article { padding: 18px; border: 1px solid var(--border); border-radius: var(--radius-lg); background: var(--surface); }
  /* Chaque logiciel garde sa couleur. */
  .mail { --accent: #2f6af5; --accent-hover: #2457d6; }
  .torrent { --accent: #7c4df0; --accent-hover: #6a3bdb; }
  .top { display: flex; align-items: center; gap: 16px; }
  .what { flex: 1; min-width: 0; }
  h2 { font: 400 17px/1.2 var(--display); letter-spacing: -0.02em; text-transform: uppercase; }
  .what p { font-size: 13.5px; }
  .version { display: flex; align-items: center; gap: 7px; margin-top: 5px; color: var(--text-dim); font-size: 12px !important; }
  .version span:not(.dot) + span::before { content: '·'; margin-right: 7px; }
  .version b { color: var(--text); }
  .acts { display: flex; flex-wrap: wrap; justify-content: flex-end; gap: 8px; }
  .work { margin-top: 16px; animation: pop 200ms var(--ease) backwards; }
  .line { display: flex; align-items: baseline; gap: 12px; margin-bottom: 8px; font-size: 13px; color: var(--text-muted); font-variant-numeric: tabular-nums; }
  .line span { flex: 1; }
  .line b { color: var(--text); font-weight: 600; }
  .bar { position: relative; height: 8px; border-radius: 8px; background: var(--surface-3); overflow: hidden; }
  .bar i { display: block; height: 100%; border-radius: inherit; background: var(--accent); transition: width 160ms linear; }
  /* Durée inconnue : un trait qui passe. */
  .bar.loop i { position: absolute; width: 35% !important; transition: none; animation: slide 1.1s ease-in-out infinite; }
  @keyframes slide { from { left: -35%; } to { left: 100%; } }
  .error { display: flex; align-items: flex-start; gap: 8px; margin-top: 14px; color: var(--danger); font-size: 13px; }
  .more { display: flex; align-items: flex-start; gap: 16px; margin-top: 14px; padding-top: 12px; border-top: 1px solid var(--line); font-size: 13px; }
  details { flex: 1; color: var(--text-muted); }
  summary { display: inline-flex; align-items: center; gap: 7px; cursor: pointer; list-style: none; }
  summary:hover { color: var(--text); }
  summary :global(.icon) { transition: rotate var(--duration) var(--ease); }
  details:not([open]) summary :global(.icon) { rotate: -90deg; }
  ul { margin: 8px 0 0; padding-left: 19px; line-height: 1.6; }
  .links { display: flex; gap: 14px; margin-left: auto; }
  .links button, .line button { padding: 0; border: 0; background: transparent; color: var(--text-dim); cursor: pointer; }
  .links button:hover:not(:disabled), .line button:hover { color: var(--text); text-decoration: underline; text-underline-offset: 3px; }
  .links button:disabled { opacity: 0.45; cursor: default; }
  @media (max-width: 640px) { .top { flex-wrap: wrap; } .acts { width: 100%; justify-content: flex-start; } }
</style>
