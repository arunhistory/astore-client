<script lang="ts">
  import { onMount } from 'svelte';
  import { request, errorMessage } from '$lib/session';
  type Registration = {
    app: { slug: string; name: string; status: string; release_date_text: string | null };
    android_action: 'notify' | 'download';
    notified_at: string | null;
    created_at: string;
  };
  let items: Registration[] = [];
  let error = '';
  let busy = true;
  async function refresh() {
    try {
      items = (await request<{ items: Registration[] }>('/v1/preregistrations')).items;
    } catch (e) {
      error = errorMessage(e);
    } finally { busy = false; }
  }
  async function remove(slug: string) {
    busy = true;
    try {
      await request('/v1/preregistrations/' + slug, { method: 'DELETE' });
      await refresh();
    } catch (e) {
      error = errorMessage(e);
    } finally { busy = false; }
  }
  onMount(refresh);
</script>
<h1>事前登録一覧</h1>
{#if error}<p role="alert">{error}</p>{/if}
{#each items as item (item.app.slug)}
  <article>
    <a href={'/apps/' + item.app.slug}>{item.app.name}</a>
    <p>{item.app.release_date_text ?? '発売予定未定'}／{item.notified_at ? '通知済み' : '登録済み'}</p>
    <button disabled={busy} on:click={() => remove(item.app.slug)}>解除</button>
  </article>
{:else}
  {#if !busy}<p>事前登録はありません。</p>{/if}
{/each}
