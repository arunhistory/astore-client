<script lang="ts">
  import { timeLabel } from '$lib/format';
  import StatusPill from '$lib/ui/StatusPill.svelte';
  import GuardSettings from '$lib/GuardSettings.svelte';
  import { page } from '$app/stores';
  import { request, errorMessage } from '$lib/session';
  import type { PageData } from './$types';
  import type { SecurityEvent } from '$lib/types';
  export let data: PageData;
  let updates = new Map<number, SecurityEvent>();
  $: rows = data.result.items.map((row) => updates.get(row.id) ?? row);
  let note = '';
  let error = '';
  let busy = false;
  async function handle(id: number, lift: boolean) {
    if (!note.trim() || busy) return;
    busy = true;
    try {
      const row = await request<SecurityEvent>(
        '/admin/v1/security-events/' + id + '/handle',
        'POST',
        { note, lift_action: lift },
      );
      updates = new Map(updates).set(id, row);
    } catch (e) {
      error = errorMessage(e);
    } finally {
      busy = false;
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
<div class="mobile-records">
  {#each rows as row (row.id)}<article>
      <h2>{row.kind}</h2>
      <p><StatusPill status={row.severity} /> / {timeLabel(row.at)} / {row.ip ?? ''}</p>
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
</div>
<div class="desktop-table surface-card">
  <table>
    <thead><tr><th>種類・時刻</th><th>重大度・処置</th><th>詳細</th><th>対応</th></tr></thead>
    <tbody>
      {#each rows as row (row.id)}
        <tr>
          <td>{row.kind}<br />{timeLabel(row.at)}<br />{row.ip ?? ''}</td>
          <td><StatusPill status={row.severity} /><br />{row.action ?? 'なし'}</td>
          <td><pre>{JSON.stringify(row.detail, null, 2)}</pre></td>
          <td>
            {#if row.handled_at}<p>対応済み：{row.handled_note}</p>{:else}
              <button disabled={busy || !note.trim()} on:click={() => handle(row.id, false)}>
                対応済みにする
              </button>
              <button
                disabled={busy || !note.trim() || !row.action}
                on:click={() => handle(row.id, true)}>一時制限解除</button
              >
            {/if}
          </td>
        </tr>
      {/each}
    </tbody>
  </table>
</div>
{#if data.result.next_cursor}<a
    href={'/admin/security?' +
      new URLSearchParams({
        ...Object.fromEntries($page.url.searchParams),
        cursor: data.result.next_cursor,
      })}>次のページ</a
  >{/if}
<GuardSettings />
