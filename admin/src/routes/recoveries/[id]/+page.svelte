<script lang="ts">
  import { timeLabel } from '$lib/format';
  import { request, errorMessage } from '$lib/session';
  import { validReason } from '$lib/model';
  import { recoveryStatusLabel, checkRows } from '$lib/recovery';
  import type { AccountRecovery } from '$lib/types';
  import type { PageData } from './$types';
  export let data: PageData;
  let item = data.item;
  let reason = '';
  let busy = false;
  let error = '';
  let message = '';
  const root = '/admin/v1/account-recoveries/' + item.id;
  async function decide(approve: boolean) {
    if (busy || !validReason(reason)) return;
    if (!confirm(approve ? 'この申請を承認しますか？' : 'この申請を断りますか？')) return;
    busy = true;
    error = '';
    try {
      await request(root + (approve ? '/approve' : '/reject'), 'POST', { reason });
      item = await request<AccountRecovery>(root);
      reason = '';
      message = approve ? '承認しました' : '断りました';
    } catch (e) {
      error = errorMessage(e);
    } finally {
      busy = false;
    }
  }
</script>

<h1>アカウント復旧の申請</h1>
<p><a href="/admin/recoveries">一覧へ戻る</a></p>
{#if error}<p role="alert">{error}</p>{/if}
{#if message}<p role="status">{message}</p>{/if}
<section>
  <p>状態：{recoveryStatusLabel(item.status)}</p>
  <p>申請日：{timeLabel(item.created_at)}</p>
  <p>申請元の IP：{item.ip ?? '—'}</p>
  <p>新しいメール：{item.new_email ?? '—'}</p>
  <p>
    対象のアカウント：{#if item.user_id}<a href={'/admin/users/' + item.user_id}>開く</a
      >{:else}見つからない{/if}
  </p>
  {#if item.ticket_id}<p><a href={'/admin/tickets/' + item.ticket_id}>問い合わせを開く</a></p>{/if}
  {#if item.decided_at}<p>決めた日：{timeLabel(item.decided_at)}</p>{/if}
  {#if item.execute_after}<p>切り替わる日：{timeLabel(item.execute_after)}</p>{/if}
</section>
<section>
  <h2>本人の確認</h2>
  {#each checkRows(item.checks) as row (row.label)}<p>{row.label}：{row.value}</p>{/each}
</section>
{#if item.status === 'pending'}
  <section>
    <h2>決める</h2>
    {#if !item.approvable}<p>確認がそろっていないので承認できません。断ることはできます。</p>{/if}
    <label>理由<input bind:value={reason} /></label>
    <button
      disabled={busy || !item.approvable || !validReason(reason)}
      on:click={() => decide(true)}>承認する</button
    >
    <button disabled={busy || !validReason(reason)} on:click={() => decide(false)}>断る</button>
  </section>
{/if}
