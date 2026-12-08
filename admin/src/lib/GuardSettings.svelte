<script lang="ts">
  import { onMount } from 'svelte';
  import { request, errorMessage } from './session';
  import type { GuardRule } from './settings';

  type Draft = { key: string; value: GuardRule };
  let rows: Draft[] = [];
  let ready = false;
  let busy = false;
  let dirty = false;
  let error = '';
  let message = '';
  let sequence = 0;
  const root = '/admin/v1/guard-rules';

  function draft(value: GuardRule): Draft {
    return {
      key: 'guard-rules-' + sequence++,
      value: { ...value },
    };
  }

  function add() {
    rows = [
      ...rows,
      draft({
        kind: '',
        window_sec: 60,
        threshold: 1,
        action: '',
        action_sec: 60,
        enabled: false,
      }),
    ];
    dirty = true;
  }

  function remove(key: string) {
    rows = rows.filter((row) => row.key !== key);
    dirty = true;
  }

  function applyRows(items: GuardRule[]) {
    rows = [...items]
      .sort((a, b) => a.kind.localeCompare(b.kind))
      .map((value) => {
        const current = rows.find((row) => row.value.kind === value.kind);
        return current ? { key: current.key, value: { ...value } } : draft(value);
      });
    ready = true;
    dirty = false;
  }

  async function load() {
    const response = await request<{ items: GuardRule[] }>(root);
    applyRows(response.items);
  }

  async function run(save = false) {
    if (busy) return;
    if (save && !confirm('検知ルールを全件置き換えますか？')) return;
    if (!save && dirty && !confirm('未保存の変更を破棄しますか？')) return;
    busy = true;
    error = '';
    message = '';
    try {
      if (save) {
        const items = rows.map(({ value }) => ({ ...value }));
        const invalid = items.some(
          (row) =>
            !row.kind.trim() ||
            !row.action.trim() ||
            ![row.window_sec, row.threshold, row.action_sec].every(Number.isSafeInteger) ||
            row.window_sec < 1 ||
            row.threshold < 1 ||
            row.action_sec < 0,
        );
        if (invalid) throw Error('ルールの必須項目を確認してください');
        if (new Set(items.map((row) => row.kind)).size !== items.length) {
          throw Error('同じ種類の検知ルールが重複しています');
        }
        const response = await request<{ items: GuardRule[] }>(root, 'PUT', { items });
        applyRows(response.items);
      } else {
        await load();
      }
      message = save ? '保存しました' : '取得しました';
    } catch (e) {
      error = errorMessage(e);
    } finally {
      busy = false;
    }
  }

  onMount(() => {
    void run();
  });
</script>

<section>
  <h2>検知ルール</h2>
  {#if error}<p role="alert">{error}</p>{/if}
  {#if message}<p role="status">{message}</p>{/if}
  <button disabled={busy} on:click={() => run()}>検知ルール取得</button>
  {#if ready}
    <form on:submit|preventDefault={() => run(true)} on:input={() => (dirty = true)}>
      {#each rows as row, i (row.key)}
        <fieldset disabled={busy}>
          <legend>検知ルール {i + 1}</legend>
          <label>種類<input bind:value={row.value.kind} required /></label>
          <label>
            検知時間（秒）<input
              type="number"
              min="1"
              step="1"
              bind:value={row.value.window_sec}
              required
            />
          </label>
          <label>
            しきい値<input
              type="number"
              min="1"
              step="1"
              bind:value={row.value.threshold}
              required
            />
          </label>
          <label>処置<input bind:value={row.value.action} required /></label>
          <label>
            処置時間（秒）<input
              type="number"
              min="0"
              step="1"
              bind:value={row.value.action_sec}
              required
            />
          </label>
          <label><input type="checkbox" bind:checked={row.value.enabled} />有効</label>
          <button type="button" on:click={() => remove(row.key)}>削除</button>
        </fieldset>
      {:else}
        <p>登録済みルールはありません。</p>
      {/each}
      <button type="button" disabled={busy} on:click={add}>検知ルール追加</button>
      <button disabled={busy || !dirty}>全件保存</button>
      {#if dirty}<p>未保存の変更があります。</p>{/if}
    </form>
  {/if}
</section>
