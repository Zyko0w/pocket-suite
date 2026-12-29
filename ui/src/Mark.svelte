<script lang="ts">
  let { id, size = 52 }: { id: string, size?: number } = $props()
  const COLORS: Record<string, string> = { mail: '#2f6af5', torrent: '#8b5cf6', calendar: '#0b8457', launcher: '#d9480f' }
  const color = $derived(COLORS[id] ?? '#6b7280')
</script>

<!-- La même poche pour tous les logiciels ; seul le dessin du milieu change. -->
<svg width={size} height={size} viewBox="0 0 1024 1024" aria-hidden="true" style:--c={color}>
  <rect width="1024" height="1024" rx="232" fill="var(--c)" />
  <path d="M300 268H724Q772 268 772 316V548Q772 626 708 674L560 786Q512 822 464 786L316 674Q252 626 252 548V316Q252 268 300 268Z" fill="#fff" />
  <g fill="none" stroke="var(--c)" stroke-linecap="round" stroke-linejoin="round">
    {#if id === 'mail'}
      <path d="M308 640L486 776Q512 794 538 776L716 640" stroke-width="18" stroke-dasharray="34 30" opacity="0.55" />
      <path d="M340 392L476 510Q512 540 548 510L684 392" stroke-width="68" />
    {:else}
      {#if id === 'calendar'}<path d="M396 232V312M628 232V312" stroke-width="92" /><path d="M396 232V312M628 232V312" stroke="#fff" stroke-width="44" />{/if}
      <path d="M308 {id === 'launcher' ? 340 : id === 'calendar' ? 408 : 352}H716" stroke-width="18" stroke-dasharray="34 30" opacity="0.55" />
      {#if id === 'torrent'}<path d="M512 432V632M420 548L512 640L604 548" stroke-width="68" />{/if}
      {#if id === 'calendar'}<path d="M412 564L486 638L616 504" stroke-width="68" />{/if}
    {/if}
  </g>
  {#if id === 'launcher'}
    <g fill="var(--c)"><rect x="392" y="412" width="104" height="104" rx="26" /><rect x="528" y="412" width="104" height="104" rx="26" /><rect x="392" y="548" width="104" height="104" rx="26" /><rect x="528" y="548" width="104" height="104" rx="52" /></g>
  {/if}
</svg>

<style>
  svg { flex: none; }
</style>
