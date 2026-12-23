<script lang="ts">
  import { goto } from '$app/navigation';
  import type { PageData } from './$types';
  export let data: PageData;
  function filter(status: string) {
    goto('/admin/crashes' + (status ? '?status=' + status : ''));
  }
</script>

<h1>クラッシュ</h1>
<label
  >状態
  <select value={data.status} on:change={(e) => filter(e.currentTarget.value)}>
    <option value="">すべて</option>
    <option value="open">開いている</option>
    <option value="closed">閉じた</option>
  </select>
</label>
{#if data.result.items.length === 0}<p>クラッシュの報告はありません。</p>{/if}
<table>
  <thead>
    <tr
      ><th>製品</th><th>メッセージ</th><th>直近 7 日</th><th>全体</th><th>最後</th><th>状態</th></tr
    >
  </thead>
  <tbody>
    {#each data.result.items as g (g.fingerprint)}
      <tr>
        <td>{g.app_name}</td>
        <td
          ><a href={'/admin/crashes/' + g.fingerprint}>{g.sample_message || '（メッセージなし）'}</a
          ></td
        >
        <td>{g.count_7d}</td>
        <td>{g.count}</td>
        <td>{new Date(g.last_seen).toLocaleString('ja-JP')}</td>
        <td>{g.status === 'open' ? '開いている' : '閉じた'}</td>
      </tr>
    {/each}
  </tbody>
</table>
{#if data.result.next_cursor}
  <a
    href={'/admin/crashes?' +
      new URLSearchParams({
        ...(data.status ? { status: data.status } : {}),
        cursor: data.result.next_cursor,
      })}>次へ</a
  >
{/if}

<style>
  table {
    width: 100%;
    border-collapse: collapse;
  }
  td,
  th {
    text-align: left;
    padding: 6px;
    border-bottom: 1px solid var(--c-line);
  }
</style>
