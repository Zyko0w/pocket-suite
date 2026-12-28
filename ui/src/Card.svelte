<script lang="ts">
  import Icon from './lib/Icon.svelte'
  import Mark from './Mark.svelte'
  import type { Entry, Progress, Release } from './lib/api'
  import { counted, describe, percent, points, stateOf } from './lib/tools'

  /** Une ligne de la liste, ou la page entière du logiciel (`full`). */
  let { app, full, release, count, work, error, locked, onshow, oninstall, oncancel, onlaunch, onuninstall, onpage }: {
    app: Entry, full: boolean, release: Release | undefined, count: number | undefined, work: Progress | undefined, error: string | undefined, locked: boolean
    onshow: (id: string | null) => void, oninstall: () => void, oncancel: () => void, onlaunch: () => void, onuninstall: () => void, onpage: () => void
  } = $props()

  const state = $derived(stateOf(app, release))
  const done = $derived(work ? percent(work) : null)
  const news = $derived(points(release?.notes ?? ''))
  const loop = $derived(!!work && (work.installing || !work.done || done === null))
</script>

{#snippet tag()}
  {#if state === 'update'}<span class="tag accent">Mise à jour</span>
  {:else if state === 'ready' && release}<span class="tag ok">À jour</span>
  {:else if state === 'absent'}<span class="tag">Non installé</span>{/if}
{/snippet}

{#snippet acts()}
  <div class="acts">
    {#if state !== 'absent'}<button type="button" class={['btn', state === 'ready' ? 'primary' : 'ghost']} disabled={!!work} onclick={onlaunch}><Icon name="play" /> Ouvrir</button>{/if}
    {#if state !== 'ready'}<button type="button" class="btn primary" disabled={locked || !release} onclick={oninstall}><Icon name="download" /> {state === 'update' ? 'Mettre à jour' : 'Installer'}</button>{/if}
  </div>
{/snippet}

{#snippet below()}
  {#if work}
    <div class="work">
      <div class={['pbar', { loop }]} role="progressbar" aria-label="{describe(work)} {app.name}" aria-valuemin="0" aria-valuemax="100" aria-valuenow={work.installing ? undefined : done ?? undefined}><i style:--p="{done ?? 0}%"></i></div>
      <div class="line mono"><span>{describe(work)}</span>
        {#if !work.installing}{#if done !== null && work.done}<b>{done}&nbsp;%</b>{/if}<button type="button" onclick={oncancel}>Annuler</button>{/if}</div>
    </div>
  {/if}
  {#if error}<p class="error" role="alert"><Icon name="warning" /> <span class="selectable">{error}</span></p>{/if}
{/snippet}

{#if !full}
  <article class={['row', app.id, work && 'live']}>
    <Mark id={app.id} size={44} />
    <div class="what">
      <div class="title"><button type="button" class="name" title="Voir {app.name}" onclick={() => onshow(app.id)}><h2>{app.name}</h2></button>{@render tag()}</div>
      <p class="muted">{app.tagline}</p>
      <p class="meta mono">
        {#if state === 'update'}<span>{app.installed} → <b>{release?.version}</b></span>{:else if app.installed ?? release}<span>v{app.installed ?? release?.version}</span>{/if}
        {#if count}<span title={counted(count)}><Icon name="download" size={12} /> {count.toLocaleString('fr')}</span>{/if}
      </p>
    </div>
    {@render acts()}
    <button type="button" class="icon-btn" title="Détails" aria-label="Détails de {app.name}" onclick={() => onshow(app.id)}><Icon name="caretRight" /></button>
    <div class="wide">{@render below()}</div>
  </article>
{:else}
  <article class={['page', app.id]}>
    <p class="crumbs eyebrow"><button type="button" onclick={() => onshow(null)}>/Logiciels</button><span>›</span><span>/{app.name.replace('Pocket ', '')}</span></p>
    <div class="hero">
      <Mark id={app.id} size={84} />
      <div class="what"><h1>{app.name}</h1><p class="muted">{app.tagline}</p></div>
      {@render acts()}
    </div>
    {@render below()}
    <dl>
      <div><dt class="eyebrow">Installée</dt><dd>{app.installed ?? '—'}</dd></div>
      <div><dt class="eyebrow">Dernière version</dt><dd class={{ on: state === 'update' }}>{release?.version ?? '—'}</dd></div>
      <div><dt class="eyebrow">Téléchargements</dt><dd>{count ? count.toLocaleString('fr') : '—'}</dd></div>
    </dl>
    {#if news.length}
      <section><h3 class="eyebrow"><i></i>Nouveautés de la {release?.version}</h3><ul class="selectable">{#each news as n (n)}<li>{n}</li>{/each}</ul></section>
    {/if}
    <div class="links">
      <button type="button" class="btn sm ghost" onclick={onpage}><Icon name="github" size={15} /> Page GitHub</button>
      {#if app.installed}<button type="button" class="btn sm danger" disabled={!!work} onclick={onuninstall}><Icon name="trash" size={15} /> Désinstaller</button>{/if}
    </div>
  </article>
{/if}

<style>
  .row { position: relative; display: grid; grid-template-columns: auto minmax(0, 1fr) auto auto; align-items: center; gap: 0 14px; padding: 16px 12px 16px 18px; border-bottom: 1px solid var(--border); animation: rise 300ms var(--ease) backwards; transition: background var(--duration) var(--ease); }
  .row:last-child { border-bottom: 0; }
  .row:nth-child(2) { animation-delay: 40ms; }
  .row::before { content: ''; position: absolute; inset: 0 auto 0 0; width: 2px; background: var(--accent); opacity: 0; transform: scaleY(0.4); transition: opacity 200ms var(--ease), transform 250ms var(--ease); }
  .row:hover { background: var(--surface-2); }
  .row:hover::before, .row.live::before { opacity: 1; transform: none; }
  .wide { grid-column: 2 / -1; padding-right: 6px; }
  .what { min-width: 0; }
  .title { display: flex; flex-wrap: wrap; align-items: center; gap: 4px 10px; }
  .name { padding: 0; border: 0; background: none; text-align: left; cursor: pointer; }
  .name:hover { color: var(--accent-text); }
  h2 { font: 400 16px/1.25 var(--display); letter-spacing: -0.02em; text-transform: uppercase; }
  .what p { font-size: 13px; }
  .tag { padding: 0 7px; border: 1px solid var(--border-strong); border-radius: 999px; color: var(--text-muted); font: 500 10px/17px var(--mono); letter-spacing: 0.06em; text-transform: uppercase; white-space: nowrap; }
  .tag.accent { border-color: var(--accent-line); background: var(--accent-soft); color: var(--accent-text); }
  .tag.ok { border-color: color-mix(in srgb, var(--success) 40%, transparent); color: var(--success); }
  .meta { display: flex; flex-wrap: wrap; gap: 2px 8px; margin-top: 5px; color: var(--text-muted); font-size: 12px !important; }
  .meta span { display: inline-flex; align-items: center; gap: 5px; }
  .meta span + span::before { content: '/'; margin-right: 3px; color: var(--text-dim); }
  .meta b { color: var(--text); }
  .acts { display: flex; flex-wrap: wrap; justify-content: flex-end; gap: 8px; }
  .work { margin-top: 14px; animation: pop 200ms var(--ease) backwards; }
  .pbar { height: 6px; border-radius: 999px; background: var(--surface-3); overflow: hidden; mask: repeating-linear-gradient(90deg, #000 0 calc(5% - 2px), transparent calc(5% - 2px) 5%); }
  .pbar i { position: relative; display: block; height: 100%; overflow: hidden; background: var(--accent); transform: translateX(calc(var(--p) - 100%)); transition: transform 200ms linear; }
  .pbar i::before { content: ''; position: absolute; inset: 0 0 0 -17px; background: repeating-linear-gradient(-45deg, rgb(255 255 255 / 0.16) 0 6px, transparent 6px 12px); background-size: 17px 17px; animation: stripes 700ms linear infinite; }
  /* Durée inconnue : un trait qui passe. */
  .pbar.loop i { width: 35%; transition: none; animation: slide 1.3s var(--ease) infinite; }
  @keyframes stripes { to { transform: translateX(17px); } }
  @keyframes slide { from { transform: translateX(-100%); } to { transform: translateX(286%); } }
  .line { display: flex; align-items: baseline; gap: 14px; margin-top: 8px; color: var(--text-muted); font-size: 12px; font-variant-numeric: tabular-nums; }
  .line span { flex: 1; }
  .line b { color: var(--text); font-weight: 600; }
  .line button { padding: 0; border: 0; background: transparent; color: var(--text-muted); cursor: pointer; }
  .line button:hover { color: var(--text); text-decoration: underline; text-underline-offset: 3px; }
  .error { display: flex; align-items: flex-start; gap: 8px; margin-top: 12px; padding: 8px 12px; border-left: 2px solid var(--danger); border-radius: 0 var(--radius-sm) var(--radius-sm) 0; background: var(--danger-soft); color: var(--danger); font-size: 13px; }

  .page { animation: rise 320ms var(--ease) backwards; }
  .crumbs button { padding: 0; border: 0; background: none; color: inherit; letter-spacing: inherit; text-transform: inherit; font: inherit; cursor: pointer; }
  .crumbs button:hover { color: var(--text); }
  .hero { display: flex; flex-wrap: wrap; align-items: center; gap: 16px 20px; margin-top: 18px; }
  .hero .what { flex: 1 1 240px; }
  h1 { margin-bottom: 8px; font: 400 32px/0.98 var(--display); letter-spacing: -0.03em; text-transform: uppercase; }
  .hero .what p { font-size: 14px; }
  dl { display: grid; grid-template-columns: repeat(3, 1fr); gap: 1px; margin: 24px 0 0; border: 1px solid var(--border); border-radius: var(--radius-lg); background: var(--border); overflow: hidden; }
  dl div { padding: 12px 16px; background: var(--surface); }
  dt { overflow: hidden; color: var(--text-dim); font-size: 10px; text-overflow: ellipsis; white-space: nowrap; }
  dd { margin: 4px 0 0; font: 600 19px/1.2 var(--mono); }
  dd.on { color: var(--accent-text); }
  section { margin-top: 14px; border: 1px solid var(--border); border-radius: var(--radius-lg); background: var(--surface); }
  h3 { display: flex; align-items: center; gap: 9px; padding: 12px 16px; border-bottom: 1px solid var(--border); }
  h3 i { width: 6px; height: 6px; border-radius: 50%; background: var(--accent); }
  ul { margin: 0; padding: 14px 16px 14px 34px; color: var(--text-muted); font-size: 13.5px; line-height: 1.65; }
  li::marker { color: var(--accent-text); }
  .links { display: flex; flex-wrap: wrap; gap: 8px; margin-top: 14px; }
  @media (max-width: 640px) { .row { grid-template-columns: auto minmax(0, 1fr) auto; } .row .acts { grid-column: 2 / -1; grid-row: 2; justify-content: flex-start; margin-top: 12px; } }
</style>
