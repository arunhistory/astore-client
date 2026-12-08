<script lang="ts">
  import { onMount } from 'svelte';
  import { request, errorMessage } from './session';
  import { keywords, move } from './settings';
  import type { SupportRule } from './settings';

  type Draft = { key: string; value: SupportRule; words: string };
  let rows: Draft[] = [];
  let ready = false;
  let busy = false;
  let dirty = false;
  let error = '';
  let message = '';
  let sequence = 0;
  const root = '/admin/v1/support-rules';

  function draft(value: SupportRule): Draft {
    return {
      key: 'support-rules-' + sequence++,
      value: { ...value },
      words: value.keywords.join('\n'),
    };
  }

  function add() {
    rows = [
      ...rows,
      draft({
        sort_order: rows.length,
        keywords: [],
        category: 'other',
        priority: 'normal',
        faq_slug: null,
        auto_reply: false,
      }),
    ];
    dirty = true;
  }

  function reorder(index: number, delta: number) {
    rows = move(rows, index, delta);
    dirty = true;
  }

  function remove(key: string) {
    rows = rows.filter((row) => row.key !== key);
    dirty = true;
  }

  function applyRows(items: SupportRule[], saved = false) {
    const used = new Set<string>();
    rows = [...items]
      .sort((a, b) => a.sort_order - b.sort_order)
      .map((value) => {
        // 保存時は送信した並び順、再取得時はサーバーのIDを優先する。
        const match = value.id ? rows.find((row) => row.value.id === value.id) : undefined;
        const fallback = saved
          ? rows[value.sort_order]
          : rows.find((row) => !row.value.id && row.value.sort_order === value.sort_order);
        const current = match ?? fallback;
        if (!current || used.has(current.key)) return draft(value);
        used.add(current.key);
        return { key: current.key, value: { ...value }, words: value.keywords.join('\n') };
      });
    ready = true;
    dirty = false;
  }

  async function load() {
    const response = await request<{ items: SupportRule[] }>(root);
    applyRows(response.items);
  }

  async function run(save = false) {
    if (busy) return;
    if (save && !confirm('分類ルールを全件置き換えますか？')) return;
    if (!save && dirty && !confirm('未保存の変更を破棄しますか？')) return;
    busy = true;
    error = '';
    message = '';
    try {
      if (save) {
        const items = rows.map(({ value, words }, index) => ({
          ...value,
          sort_order: index,
          keywords: keywords(words),
          faq_slug: value.faq_slug?.trim() || null,
        }));
        const invalid = items.some(
          (row) => !row.keywords.length || !row.category.trim() || !row.priority.trim(),
        );
        if (invalid) throw Error('ルールの必須項目を確認してください');
        const response = await request<{ items: SupportRule[] }>(root, 'PUT', { items });
        applyRows(response.items, true);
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
  <h2>自動分類ルール</h2>
  {#if error}<p role="alert">{error}</p>{/if}
  {#if message}<p role="status">{message}</p>{/if}
  <button disabled={busy} on:click={() => run()}>分類ルール取得</button>
  {#if ready}
    <form on:submit|preventDefault={() => run(true)} on:input={() => (dirty = true)}>
      {#each rows as row, i (row.key)}
        <fieldset disabled={busy}>
          <legend>分類ルール {i + 1}</legend>
          <label>
            キーワード（1行に1件）<textarea bind:value={row.words} required></textarea>
          </label>
          <label>種別<input bind:value={row.value.category} required /></label>
          <label>
            優先度<select bind:value={row.value.priority}>
              <option value="low">低</option>
              <option value="normal">通常</option>
              <option value="high">高</option>
            </select>
          </label>
          <label>FAQ Slug（任意）<input bind:value={row.value.faq_slug} /></label>
          <label><input type="checkbox" bind:checked={row.value.auto_reply} />自動返信</label>
          <button type="button" disabled={i === 0} on:click={() => reorder(i, -1)}> 上へ </button>
          <button type="button" disabled={i === rows.length - 1} on:click={() => reorder(i, 1)}>
            下へ
          </button>
          <button type="button" on:click={() => remove(row.key)}>削除</button>
        </fieldset>
      {:else}
        <p>登録済みルールはありません。</p>
      {/each}
      <button type="button" disabled={busy} on:click={add}>分類ルール追加</button>
      <button disabled={busy || !dirty}>全件保存</button>
      {#if dirty}<p>未保存の変更があります。</p>{/if}
    </form>
  {/if}
</section>
