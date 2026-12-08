<script lang="ts">
  import { onMount } from 'svelte';
  import { request, errorMessage } from './session';
  import { fetchAll, move } from './settings';
  import type { KnownIssue } from './settings';
  import KnownIssueRow from './KnownIssueRow.svelte';

  type Input = Omit<KnownIssue, 'id'>;
  let rows: KnownIssue[] = [];
  let busy = false;
  let error = '';
  let ready = false;
  let revision = 0;
  let rowRevisions = new Map<string, number>();
  const empty: Input = { app_id: null, keywords: [], reply: '', active: true };
  const root = '/admin/v1/known-issues';

  async function reload(reset = true) {
    rows = await fetchAll<KnownIssue>(root);
    if (reset) {
      rowRevisions = new Map(rows.map((row) => [row.id, revision + 1]));
    }
    revision++;
    ready = true;
  }

  async function run(fn: () => Promise<void>) {
    if (busy) return;
    busy = true;
    error = '';
    try {
      await fn();
    } catch (e) {
      error = errorMessage(e);
    } finally {
      busy = false;
    }
  }

  async function save(value: Input, id?: string) {
    await run(async () => {
      await request(id ? root + '/' + id : root, id ? 'PATCH' : 'POST', value);
      if (id) rowRevisions = new Map(rowRevisions).set(id, revision + 1);
      await reload(false);
    });
  }

  async function remove(id: string) {
    if (!confirm('この既知不具合を削除しますか？')) return;
    await run(async () => {
      await request(root + '/' + id, 'DELETE');
      await reload(false);
    });
  }

  onMount(() => {
    void run(reload);
  });
</script>

<section>
  <h2>既知の不具合</h2>
  {#if error}<p role="alert">{error}</p>{/if}
  <button disabled={busy} on:click={() => run(reload)}>既知不具合一覧取得</button>
  {#if ready}
    <p>並び替えは表示のみです。APIには保存用の並び順がありません。</p>
    {#each rows as row, i (row.id + ':' + (rowRevisions.get(row.id) ?? 0))}
        <article>
          <button disabled={busy || i === 0} on:click={() => (rows = move(rows, i, -1))}>
            上へ
          </button>
          <button
            disabled={busy || i === rows.length - 1}
            on:click={() => (rows = move(rows, i, 1))}
          >
            下へ
          </button>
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
    {#key revision}
      <KnownIssueRow row={empty} creating {busy} save={(value) => save(value)} />
    {/key}
  {/if}
</section>
