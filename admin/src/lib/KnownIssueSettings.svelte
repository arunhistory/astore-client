<script lang="ts">
  import { onMount } from 'svelte';
  import { request, errorMessage } from './session';
  import { fetchAll } from './settings';
  import type { KnownIssue } from './settings';
  import KnownIssueRow from './KnownIssueRow.svelte';

  type Input = Omit<KnownIssue, 'id'>;
  let rows: KnownIssue[] = [];
  let busy = false;
  let error = '';
  let message = '';
  let ready = false;
  const empty: Input = { app_id: null, keywords: [], reply: '', active: true };
  const root = '/admin/v1/known-issues';

  async function reload() {
    rows = await fetchAll<KnownIssue>(root);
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

  async function save(value: Input, id?: string) {
    return run(async () => {
      const saved = await request<KnownIssue>(
        id ? root + '/' + id : root,
        id ? 'PATCH' : 'POST',
        value,
      );
      // 保存した行だけを置き換え、追加フォームと他の行を維持する。
      rows = id ? rows.map((row) => (row.id === id ? saved : row)) : [...rows, saved];
      return id ? saved : empty;
    });
  }

  async function remove(id: string) {
    if (busy || !confirm('この既知不具合を削除しますか？')) return;
    await run(async () => {
      await request(root + '/' + id, 'DELETE');
      rows = rows.filter((row) => row.id !== id);
    });
  }

  onMount(() => {
    void run(reload);
  });
</script>

<section>
  <h2>既知の不具合</h2>
  {#if error}<p role="alert">{error}</p>{/if}
  {#if message}<p role="status">{message}</p>{/if}
  <button disabled={busy} on:click={() => run(reload)}>既知不具合一覧取得</button>
  {#if ready}
    {#each rows as row (row.id)}
      <article>
        <KnownIssueRow
          {row}
          {busy}
          save={(value) => save(value, row.id)}
          remove={() => remove(row.id)}
        />
      </article>
    {:else}
      <p>登録済みの既知不具合はありません。</p>
    {/each}
    <KnownIssueRow row={empty} creating {busy} save={(value) => save(value)} />
  {/if}
</section>
