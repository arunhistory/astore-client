<script lang="ts">
  import { page } from '$app/stores';
  import { request, errorMessage } from '$lib/session';
  import type { PageData } from './$types';
  import type { SecurityEvent } from '$lib/types';
  export let data: PageData;
  $: rows = data.result.items;
  let note = '';
  let error = '';
  let busy = false;
  let rulesText = '';
  async function handle(id: number, lift: boolean) {
    if (!note.trim() || busy) return;
    busy = true;
    try {
      const row = await request<SecurityEvent>(
        '/admin/v1/security-events/' + id + '/handle',
        'POST',
        { note, lift_action: lift },
      );
      rows = rows.map((r) => (r.id === id ? row : r));
    } catch (e) {
      error = errorMessage(e);
    } finally {
      busy = false;
    }
  }
  async function rules(save = false) {
    try {
      if (save) {
        if (!confirm('検知ルールを全件置き換えますか？')) return;
        await request('/admin/v1/guard-rules', 'PUT', JSON.parse(rulesText));
      }
      rulesText = JSON.stringify(await request('/admin/v1/guard-rules'), null, 2);
    } catch (e) {
      error = errorMessage(e);
    }
  }
</script>

<h1>セキュリティ</h1>
{#if error}<p role="alert">{error}</p>{/if}
<form action="/admin/security">
  <label>重大度<input name="severity" value={$page.url.searchParams.get('severity') ?? ''} /></label
  >
  <label>種類<input name="kind" value={$page.url.searchParams.get('kind') ?? ''} /></label>
  <label
    >処理済み<select name="handled"
      ><option value="">すべて</option><option value="true">処理済み</option><option value="false"
        >未処理</option
      ></select
    ></label
  >
  <button>絞り込み</button>
</form>
<label>対応メモ<input bind:value={note} /></label>
{#each rows as row (row.id)}<article>
    <h2>{row.kind}</h2>
    <p>{row.severity} / {row.at} / {row.ip ?? ''}</p>
    <p>自動処置：{row.action ?? 'なし'}</p>
    <pre>{JSON.stringify(row.detail, null, 2)}</pre>
    {#if row.handled_at}<p>対応済み：{row.handled_note}</p>{:else}
      <button disabled={busy || !note.trim()} on:click={() => handle(row.id, false)}
        >対応済みにする</button
      >
      <button disabled={busy || !note.trim() || !row.action} on:click={() => handle(row.id, true)}
        >一時制限解除</button
      >
    {/if}
  </article>{/each}
{#if data.result.next_cursor}<a
    href={'/admin/security?' +
      new URLSearchParams({
        ...Object.fromEntries($page.url.searchParams),
        cursor: data.result.next_cursor,
      })}>次のページ</a
  >{/if}
<section>
  <h2>検知ルール</h2>
  <button on:click={() => rules()}>取得</button>
  <label>ルールJSON<textarea bind:value={rulesText} rows="12"></textarea></label>
  <button disabled={!rulesText} on:click={() => rules(true)}>全件保存</button>
</section>
