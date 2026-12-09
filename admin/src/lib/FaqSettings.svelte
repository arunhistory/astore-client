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
  let ready = false;
  let empty: AdminFaq = { slug: '', title: '', body_md: '', app_slug: null, sort_order: 0 };
  const root = '/admin/v1/faqs';

  function setRows(next: AdminFaq[]) {
    rows = [...next].sort((a, b) => a.sort_order - b.sort_order);
    empty = {
      slug: '',
      title: '',
      body_md: '',
      app_slug: null,
      sort_order: Math.max(-1, ...rows.map((row) => row.sort_order)) + 1,
    };
  }

  async function reload() {
    setRows(await fetchAll<AdminFaq>(root));
    ready = true;
  }

  async function run<T>(fn: () => Promise<T>): Promise<T | null> {
    if (busy) return null;
    busy = true;
    error = '';
    message = '';
    try {
      const result = await fn();
      message = '保存・取得しました';
      return result;
    } catch (e) {
      error = errorMessage(e);
      return null;
    } finally {
      busy = false;
    }
  }

  async function save(value: AdminFaq, original?: string) {
    return run(async () => {
      const body = { ...value, app_slug: value.app_slug?.trim() || null };
      if (!Number.isSafeInteger(body.sort_order) || body.sort_order < 0) {
        throw Error('並び順を確認してください');
      }
      if (rows.some((row) => row.slug === body.slug && row.slug !== original)) {
        throw Error('同じSlugのFAQが存在します');
      }
      const saved = await request<AdminFaq>(
        original ? root + '/' + encodeURIComponent(original) : root,
        original ? 'PATCH' : 'POST',
        body,
      );
      // 保存した行だけを置き換え、他の行の入力フォームを維持する。
      setRows(
        original ? rows.map((row) => (row.slug === original ? saved : row)) : [...rows, saved],
      );
      return original ? saved : empty;
    });
  }

  async function remove(slug: string) {
    if (busy || !confirm('このFAQを削除しますか？')) return;
    await run(async () => {
      await request(root + '/' + encodeURIComponent(slug), 'DELETE');
      setRows(rows.filter((row) => row.slug !== slug));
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
  {/if}
</section>
