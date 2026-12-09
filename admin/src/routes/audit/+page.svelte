<script lang="ts">
  import StatusPill from '$lib/ui/StatusPill.svelte';
  import { timeLabel } from '$lib/format';
  import { page } from '$app/stores';
  import { request, errorMessage } from '$lib/session';
  import type { PageData } from './$types';
  export let data: PageData;
  const filters = [
    ['actor_type', '操作者種別'],
    ['action', '操作'],
    ['target_id', '対象ID'],
    ['from', '開始日時（RFC3339）'],
    ['to', '終了日時（RFC3339）'],
  ];
  let result: {
    ok: boolean;
    checked: number;
    broken_at_id: number | null;
    checked_at: string;
  } | null = null;
  let error = '';
  async function verify() {
    try {
      result = await request('/admin/v1/audit-logs/verify');
    } catch (e) {
      error = errorMessage(e);
    }
  }
</script>

<h1>監査ログ</h1>
<form action="/admin/audit">
  {#each filters as [key, label] (key)}
    <label>{label}<input name={key} value={$page.url.searchParams.get(key) ?? ''} /></label>
  {/each}
  <button>検索</button>
</form>
<button on:click={verify}>改ざん検査結果を取得</button>
{#if error}<p role="alert">{error}</p>{/if}
{#if result}<p role="status">
    {result.ok ? '正常' : '不一致'} / {result.checked}件 / {timeLabel(result.checked_at)} / {result.broken_at_id ??
      '—'}
  </p>{/if}
<div class="mobile-records">
  {#each data.result.items as row (row.id)}<article>
      <h2>{row.action}</h2>
      <StatusPill status={row.actor_type} />
      <p>{timeLabel(row.at)} / {row.actor_type} / {row.actor_id ?? '—'} / {row.target_id ?? '—'}</p>
      <pre>{JSON.stringify(row.detail, null, 2)}</pre>
    </article>{/each}
</div>
<div class="desktop-table surface-card">
  <table>
    <thead><tr><th>時刻</th><th>操作</th><th>操作者・対象</th><th>詳細</th></tr></thead>
    <tbody>
      {#each data.result.items as row (row.id)}
        <tr
          ><td>{timeLabel(row.at)}</td><td>{row.action}</td>
          <td
            ><StatusPill status={row.actor_type} />
            {row.actor_id ?? '—'}
            / {row.target_id ?? '—'}</td
          >
          <td><pre>{JSON.stringify(row.detail, null, 2)}</pre></td></tr
        >
      {/each}
    </tbody>
  </table>
</div>
{#if data.result.next_cursor}<a
    href={'/admin/audit?' +
      new URLSearchParams({
        ...Object.fromEntries($page.url.searchParams),
        cursor: data.result.next_cursor,
      })}>次のページ</a
  >{/if}
