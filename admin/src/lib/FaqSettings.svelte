<script lang="ts">
  import { onMount } from 'svelte';
  import { request, errorMessage } from './session';
  import { fetchAll } from './settings';
  import type { AdminFaq } from './settings';
  import FaqRow from './FaqRow.svelte';

  let rows: AdminFaq[] = [];
  let busy = false;
  let error = '';
  let message = '';
  let revision = 0;
  let ready = false;
  let empty: AdminFaq = { slug: '', title: '', body_md: '', app_slug: null, sort_order: 0 };
  const root = '/admin/v1/faqs';

  async function reload() {
    rows = (await fetchAll<AdminFaq>(root)).sort((a, b) => a.sort_order - b.sort_order);
    empty = {
      slug: '',
      title: '',
      body_md: '',
      app_slug: null,
      sort_order: Math.max(-1, ...rows.map((row) => row.sort_order)) + 1,
    };
    revision++;
    ready = true;
  }

  async function run(fn: () => Promise<void>) {
    if (busy) return;
    busy = true;
    error = '';
    message = '';
    try {
      await fn();
      message = '保存・取得しました';
    } catch (e) {
      error = errorMessage(e);
    } finally {
      busy = false;
    }
  }

  async function save(value: AdminFaq, original?: string) {
    await run(async () => {
      const body = { ...value, app_slug: value.app_slug?.trim() || null };
      if (!Number.isSafeInteger(body.sort_order) || body.sort_order < 0) {
        throw Error('並び順を確認してください');
      }
      await request(
        original ? root + '/' + encodeURIComponent(original) : root,
        original ? 'PATCH' : 'POST',
        body,
      );
      await reload();
    });
  }

  async function remove(slug: string) {
    if (!confirm('このFAQを削除しますか？')) return;
    await run(async () => {
      await request(root + '/' + encodeURIComponent(slug), 'DELETE');
      await reload();
    });
  }

  onMount(() => {
    void run(reload);
  });
</script>

<section>
  <h2>FAQ管理</h2>
  {#if error}<p role="alert">{error}</p>{/if}
  {#if message}<p role="status">{message}</p>{/if}
  <button disabled={busy} on:click={() => run(reload)}>FAQ一覧取得</button>
  {#if ready}
    <p>並び順の小さいFAQから表示されます。</p>
    {#key revision}
      {#each rows as row (row.slug)}
        <FaqRow
          {row}
          {busy}
          save={(value) => save(value, row.slug)}
          remove={() => remove(row.slug)}
        />
      {:else}
        <p>登録済みFAQはありません。</p>
      {/each}
      <FaqRow row={empty} creating {busy} save={(value) => save(value)} />
    {/key}
  {/if}
</section>
