<script lang="ts">
  import { invalidateAll } from '$app/navigation';
  import { request, errorMessage } from '$lib/session';
  import { segment } from '$lib/api';
  import {
    canRefund,
    orderStatusLabels,
    payTypeLabels,
    refundBody,
    refundReasons,
    yen,
    type RefundForm,
  } from '$lib/payments-admin';
  import type { PageData } from './$types';
  export let data: PageData;
  $: order = data.order;
  let busy = false;
  let error = '';
  let message = '';
  let remote: { status: string; amount_jpy: number; pay_type: string } | null = null;
  let refunding = false;
  let form: RefundForm = {
    reason: '',
    note: '',
    revoke: null,
    manual: false,
    manualAmount: 0,
    manualDate: '',
  };
  let chargeback = false;
  let chargebackNote = '';
  const base = () => '/admin/v1/payments/orders/' + segment(order.id);

  async function run(work: () => Promise<void>) {
    if (busy) return;
    busy = true;
    error = '';
    message = '';
    try {
      await work();
    } catch (e) {
      error = errorMessage(e);
    } finally {
      busy = false;
    }
  }
  const refresh = () =>
    run(async () => {
      const result = await request<{ remote: typeof remote }>(base() + '/refresh', 'POST');
      remote = result.remote;
      message = remote ? 'fincode に聞き直しました' : 'fincode に決済がありません';
      await invalidateAll();
    });
  const refund = () =>
    run(async () => {
      await request(base() + '/refund', 'POST', refundBody(form));
      refunding = false;
      message = '返金しました';
      await invalidateAll();
    });
  const doChargeback = () =>
    run(async () => {
      await request(base() + '/chargeback', 'POST', { note: chargebackNote.trim() });
      chargeback = false;
      message = 'チャージバックを記録しました（アカウントを停止しました）';
      await invalidateAll();
    });
  function openRefund() {
    refunding = true;
    form = {
      reason: '',
      note: '',
      revoke: null,
      manual: false,
      manualAmount: order.amount_jpy,
      manualDate: '',
    };
  }
</script>

<p><a href="/admin/orders">一覧へ戻る</a></p>
<h1>注文 {order.id}</h1>
{#if error}<p role="alert">{error}</p>{/if}
{#if message}<p role="status">{message}</p>{/if}
<dl class="card">
  <dt>製品</dt>
  <dd>{order.app_name}／{order.product_name}</dd>
  <dt>金額</dt>
  <dd>{yen(order.amount_jpy)}（税込）</dd>
  <dt>状態</dt>
  <dd>
    {orderStatusLabels[order.status] ?? order.status}{order.review ? '（金額が合わず要確認）' : ''}
  </dd>
  <dt>支払い方法</dt>
  <dd>
    {order.pay_type ? (payTypeLabels[order.pay_type] ?? order.pay_type) : '—'}（{order.pay_with}）
  </dd>
  <dt>利用者</dt>
  <dd><a href={'/admin/users/' + order.user_id}>{order.user_id}</a></dd>
  <dt>fincode の注文番号</dt>
  <dd><code>{order.fincode_order_id}</code></dd>
  <dt>作成</dt>
  <dd>{new Date(order.created_at).toLocaleString('ja-JP')}</dd>
  {#if order.paid_at}<dt>支払い</dt>
    <dd>{new Date(order.paid_at).toLocaleString('ja-JP')}</dd>{/if}
  {#if order.pay_due_at}<dt>支払い期限</dt>
    <dd>{new Date(order.pay_due_at).toLocaleString('ja-JP')}</dd>{/if}
  {#if order.refunded_at}
    <dt>返金・チャージバック</dt>
    <dd>
      {new Date(order.refunded_at).toLocaleString('ja-JP')}
      {order.refund_reason
        ? '・' +
          (refundReasons.find((r) => r.id === order.refund_reason)?.label ?? order.refund_reason)
        : ''}
      {order.manual_refund_jpy
        ? '・手で返金 ' + yen(order.manual_refund_jpy) + '（' + order.manual_refunded_on + '）'
        : ''}
      {order.revoke_on_refund ? '・権利を止めた' : ''}
    </dd>
    {#if order.refund_note}<dt>メモ</dt>
      <dd>{order.refund_note}</dd>{/if}
  {/if}
</dl>
<div class="actions">
  <button disabled={busy} on:click={refresh}>fincode の状態を聞き直す</button>
  {#if order.status === 'paid'}
    <button disabled={busy} on:click={openRefund}>返金する</button>
    <button disabled={busy} on:click={() => ((chargeback = true), (chargebackNote = ''))}
      >チャージバック</button
    >
  {/if}
</div>
{#if remote}
  <p>
    fincode：{remote.status}・{yen(remote.amount_jpy)}・{payTypeLabels[remote.pay_type] ??
      remote.pay_type}
  </p>
{/if}

{#if refunding}
  <form class="card" on:submit|preventDefault={refund}>
    <h2>返金</h2>
    <p>返金は重大なときだけです（二重請求・運営の原因など）。TOTP の確認があります。</p>
    <label
      >理由（必須）
      <select bind:value={form.reason} name="refund-reason">
        <option value="">選んでください</option>
        {#each refundReasons as r (r.id)}<option value={r.id}>{r.label}</option>{/each}
      </select>
    </label>
    <label>メモ（必須）<textarea bind:value={form.note} maxlength="1000"></textarea></label>
    <fieldset>
      <legend>入手した製品・コインを</legend>
      <label
        ><input type="radio" name="revoke" value={true} bind:group={form.revoke} /> 止める（取り上げる）</label
      >
      <label
        ><input type="radio" name="revoke" value={false} bind:group={form.revoke} /> そのまま使えるようにする</label
      >
    </fieldset>
    <label
      ><input type="checkbox" bind:checked={form.manual} /> fincode で取り消せなかったので、本人の口座へ振り込んで返した</label
    >
    {#if form.manual}
      <label
        >返した金額<input
          type="number"
          min="1"
          max={order.amount_jpy}
          bind:value={form.manualAmount}
        /></label
      >
      <label>振り込んだ日<input type="date" bind:value={form.manualDate} /></label>
    {/if}
    <button disabled={busy || !canRefund(form, order)}>返金する</button>
    <button type="button" on:click={() => (refunding = false)}>やめる</button>
  </form>
{/if}
{#if chargeback}
  <form class="card" on:submit|preventDefault={doChargeback}>
    <h2>チャージバック</h2>
    <p>権利を止め、アカウントを停止します（解くのは運営だけ）。TOTP の確認があります。</p>
    <label
      >メモ（必須。fincode からの連絡の内容など）<textarea
        bind:value={chargebackNote}
        maxlength="1000"
      ></textarea></label
    >
    <button disabled={busy || chargebackNote.trim() === ''}>記録する</button>
    <button type="button" on:click={() => (chargeback = false)}>やめる</button>
  </form>
{/if}

<h2>権利</h2>
{#if data.entitlements.length === 0}<p>この注文の権利はありません（コインなど）。</p>{/if}
<ul>
  {#each data.entitlements as e, i (i)}
    <li>
      {e.status === 'active' ? '有効' : '停止'}{e.revoke_reason
        ? '（' + e.revoke_reason + '）'
        : ''}・{new Date(e.granted_at).toLocaleString('ja-JP')}
    </li>
  {/each}
</ul>
{#if data.wallet_ledger.length}
  <h2>コインの記録</h2>
  <ul>
    {#each data.wallet_ledger as l, i (i)}
      <li>{l.currency}：{l.delta > 0 ? '+' : ''}{l.delta}（残り {l.balance_after}・{l.reason}）</li>
    {/each}
  </ul>
{/if}

<style>
  dl {
    display: grid;
    grid-template-columns: max-content 1fr;
    gap: 6px 16px;
  }
  dt {
    font-weight: bold;
  }
  dd {
    margin: 0;
  }
  .actions {
    display: flex;
    flex-wrap: wrap;
    gap: 8px;
    margin: 12px 0;
  }
  label {
    display: block;
    margin: 8px 0;
  }
  textarea {
    display: block;
    width: 100%;
    min-height: 64px;
  }
</style>
