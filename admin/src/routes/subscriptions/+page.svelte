<script lang="ts">
  import { goto, invalidateAll } from '$app/navigation';
  import { request, errorMessage } from '$lib/session';
  import { segment } from '$lib/api';
  import { yen } from '$lib/payments-admin';
  import {
    canStop,
    contractLabels,
    contractSummary,
    periodLabels,
    type AdminSubscription,
  } from '$lib/subscriptions-admin';
  import type { PageData } from './$types';
  export let data: PageData;
  let status = data.filters.status ?? '';
  let userId = data.filters.user_id ?? '';
  let target: AdminSubscription | null = null;
  let reason = '';
  let busy = false;
  let error = '';
  let message = '';
  $: selling = data.payments?.subscription_enabled === true;
  $: paymentsOn = data.payments?.enabled === true;

  function search() {
    const q = new URLSearchParams();
    if (status) q.set('status', status);
    if (userId.trim()) q.set('user_id', userId.trim());
    goto('/admin/subscriptions?' + q.toString());
  }
  async function run(work: () => Promise<void>) {
    if (busy) return;
    busy = true;
    error = '';
    message = '';
    try {
      await work();
      await invalidateAll();
    } catch (e) {
      error = errorMessage(e);
    } finally {
      busy = false;
    }
  }
  const toggle = () =>
    run(async () => {
      const next = !selling;
      await request('/admin/v1/client-config', 'PUT', {
        payments: { ...data.payments, subscription_enabled: next },
      });
      message = next ? 'サブスクの販売を始めました' : '新しい申し込みを止めました';
    });
  const stop = () =>
    run(async () => {
      if (!target) return;
      await request('/admin/v1/payments/subscriptions/' + segment(target.id) + '/cancel', 'POST', {
        reason: reason.trim(),
      });
      target = null;
      reason = '';
      message = '次からの引き落としを止めました';
    });
</script>

<h1>サブスク</h1>
{#if error}<p role="alert">{error}</p>{/if}
{#if message}<p role="status">{message}</p>{/if}
<section class="card">
  <h2>販売：{selling ? 'オン' : 'オフ'}</h2>
  <p>
    オフの間は、プランを公開できず、新しく申し込めません。今ある契約の更新は続きます。変更には TOTP
    が必要です。
  </p>
  {#if !paymentsOn}<p>課金そのものが停止中なので、オンにしても申し込みはできません。</p>{/if}
  <button disabled={busy || !data.payments} on:click={toggle}
    >{selling ? '新しい申し込みを止める' : '販売を始める'}</button
  >
</section>
<form class="card filters" on:submit|preventDefault={search}>
  <label
    >状態
    <select bind:value={status}>
      <option value="">すべて</option>
      {#each Object.entries(contractLabels) as [id, label] (id)}<option value={id}>{label}</option
        >{/each}
    </select>
  </label>
  <label>利用者の ID<input bind:value={userId} /></label>
  <button>絞り込む</button>
</form>
{#if data.items.length === 0}<p>該当する契約はありません。</p>{/if}
{#each data.items as s (s.id)}
  <article class="card">
    <h3>{s.app_name}／{s.product_name}</h3>
    <p>
      {periodLabels[s.period] ?? s.period}
      {yen(s.amount_jpy)} ／ これまでの支払い {yen(s.paid_jpy)}
    </p>
    <p>{contractSummary(s)}</p>
    {#if s.remote_pending}<p role="alert">
        fincode の停止が終わっていません（自動で続けます）。
      </p>{/if}
    <p class="small">
      申し込み {new Date(s.created_at).toLocaleString('ja-JP')} ／ fincode {s.remote_id ?? '—'}
    </p>
    <p>
      <a href={'/admin/users/' + s.user_id}>利用者を見る</a>
      <a href={'/admin/orders?user_id=' + s.user_id}>注文を見る</a>
    </p>
    {#if target?.id === s.id}
      <form on:submit|preventDefault={stop}>
        <label>理由（必須）<textarea maxlength="500" bind:value={reason}></textarea></label>
        <p>次の引き落としから止めます。払った期間の終わりまでは使えます。</p>
        <button disabled={busy || !canStop(s, reason)}>止める（TOTP確認）</button>
        <button type="button" on:click={() => (target = null)}>やめる</button>
      </form>
    {:else if s.renew && ['starting', 'active', 'past_due'].includes(s.status)}
      <button
        disabled={busy}
        on:click={() => {
          target = s;
          reason = '';
        }}>この契約を止める</button
      >
    {/if}
  </article>
{/each}

<style>
  .filters {
    display: flex;
    flex-wrap: wrap;
    gap: 12px;
    align-items: end;
  }
  .small {
    overflow-wrap: anywhere;
  }
</style>
