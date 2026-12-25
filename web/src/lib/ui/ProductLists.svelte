<script lang="ts">
  import { onMount } from 'svelte';
  import { me, request, errorMessage } from '$lib/session';
  import { json } from '$lib/api';
  import t from '$lib/i18n/ja.json';
  import type { AppSummary } from '$lib/types';
  export let slug = '';
  export let upcoming = false;
  type Registration = {
    app: Pick<AppSummary, 'slug' | 'name'>;
    android_action: 'notify' | 'download';
    notified_at: string | null;
  };
  let registrations: Registration[] = [];
  let wishes: AppSummary[] = [];
  let busy = false;
  let ready = false;
  let error = '';
  const controller = new AbortController();
  const { signal } = controller;
  $: wished = wishes.some((item) => item.slug === slug);
  $: registered = registrations.find((item) => item.app.slug === slug);
  $: returnTo = slug ? '/apps/' + slug : '/me/lists';

  async function refresh() {
    if (!$me || busy || signal.aborted) return;
    busy = true;
    error = '';
    try {
      const [wish, pre] = await Promise.all([
        request<{ items: AppSummary[] }>('/v1/wishlist', { signal }),
        !slug || upcoming
          ? request<{ items: Registration[] }>('/v1/preregistrations', { signal })
          : { items: [] },
      ]);
      wishes = wish.items;
      registrations = pre.items;
      ready = true;
    } catch (e) {
      error = errorMessage(e);
    } finally {
      busy = false;
    }
  }

  async function update(list: 'wishlist' | 'preregistrations', target: string, add: boolean) {
    if (!$me || busy || !ready || signal.aborted) return;
    busy = true;
    error = '';
    try {
      const body = add && list === 'preregistrations' ? { android_action: 'notify' } : undefined;
      await request('/v1/' + list + '/' + encodeURIComponent(target), {
        ...json(add ? 'PUT' : 'DELETE', body),
        signal,
      });
      ready = false;
    } catch (e) {
      error = errorMessage(e);
      return;
    } finally {
      busy = false;
    }
    await refresh();
  }

  onMount(() => {
    void refresh();
    return () => controller.abort();
  });
</script>

{#if !$me}
  <a class="button outline" href={'/login?return_to=' + encodeURIComponent(returnTo)}
    >{slug ? t['list.login'] : t.login}</a
  >
{:else}
  {#if error}
    <p role="alert">{error}</p>
    <button disabled={busy} on:click={refresh}>{t.refresh}</button>
  {/if}
  {#if !ready && busy}<p role="status">{t.load}</p>{/if}
  {#if ready && slug}
    <button disabled={busy} on:click={() => update('wishlist', slug, !wished)}>
      {wished ? t['list.wish.remove'] : t['list.wish.add']}
    </button>
    {#if upcoming}
      <button disabled={busy} on:click={() => update('preregistrations', slug, !registered)}>
        {registered ? t['list.pre.remove'] : t['list.pre.add']}
      </button>
      <p>{t['list.hint']}</p>
    {/if}
    <a href="/me/lists">{t['list.title']}</a>
  {:else if ready}
    <h2>{t['list.wish']}</h2>
    {#each wishes as item (item.slug)}
      <article class="app-row">
        <a href={'/apps/' + item.slug}>{item.name}</a>
        <button disabled={busy} on:click={() => update('wishlist', item.slug, false)}>
          {t['list.wish.remove']}
        </button>
      </article>
    {:else}<p>{t['list.empty']}</p>{/each}
    <h2>{t['list.pre']}</h2>
    <p>{t['list.hint']}</p>
    {#each registrations as item (item.app.slug)}
      {@const auto = item.android_action === 'download'}
      <article>
        <a href={'/apps/' + item.app.slug}>{item.app.name}</a>
        <p>{item.notified_at ? t['list.done'] : auto ? t['list.auto'] : t['list.notify']}</p>
        {#if auto && !item.notified_at}
          <button disabled={busy} on:click={() => update('preregistrations', item.app.slug, true)}>
            {t['list.change']}
          </button>
        {/if}
        <button disabled={busy} on:click={() => update('preregistrations', item.app.slug, false)}>
          {t['list.pre.remove']}
        </button>
      </article>
    {:else}<p>{t['list.empty']}</p>{/each}
  {/if}
{/if}
