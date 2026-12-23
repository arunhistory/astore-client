<script lang="ts">
  import { goto } from '$app/navigation';
  import { orderStatusLabels, payTypeLabels, yen } from '$lib/payments-admin';
  import type { PageData } from './$types';
  export let data: PageData;
  let status = data.filters.status ?? '';
  let from = data.filters.from ?? '';
  let to = data.filters.to ?? '';
  let userId = data.filters.user_id ?? '';
  let review = data.filters.review === 'true';
  function search() {
    const q = new URLSearchParams();
    if (status) q.set('status', status);
    if (from) q.set('from', from);
    if (to) q.set('to', to);
    if (userId.trim()) q.set('user_id', userId.trim());
    if (review) q.set('review', 'true');
    goto('/admin/orders?' + q.toString());
  }
</script>

<h1>注文</h1>
<form class="card filters" on:submit|preventDefault={search}>
  <label
    >状態
    <select bind:value={status}>
      <option value="">すべて</option>
      {#each Object.entries(orderStatusLabels) as [id, label] (id)}<option value={id}
          >{label}</option
        >{/each}
    </select>
  </label>
  <label>開始日<input type="date" bind:value={from} /></label>
  <label>終了日<input type="date" bind:value={to} /></label>
  <label>利用者の ID<input bind:value={userId} /></label>
  <label><input type="checkbox" bind:checked={review} /> 金額が合わず確認が要るものだけ</label>
  <button>絞り込む</button>
</form>
{#if data.items.length === 0}<p>該当する注文はありません。</p>{/if}
<table>
  <thead>
    <tr><th>日時</th><th>製品</th><th>金額</th><th>支払い方法</th><th>状態</th></tr>
  </thead>
  <tbody>
    {#each data.items as o (o.id)}
      <tr>
        <td>{new Date(o.created_at).toLocaleString('ja-JP')}</td>
        <td><a href={'/admin/orders/' + o.id}>{o.app_name}／{o.product_name}</a></td>
        <td>{yen(o.amount_jpy)}</td>
        <td>{o.pay_type ? (payTypeLabels[o.pay_type] ?? o.pay_type) : '—'}</td>
        <td>{orderStatusLabels[o.status] ?? o.status}{o.review ? '（要確認）' : ''}</td>
      </tr>
    {/each}
  </tbody>
</table>

<style>
  .filters {
    display: flex;
    flex-wrap: wrap;
    gap: 12px;
    align-items: end;
  }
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
