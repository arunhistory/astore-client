<script lang="ts">
  import { request, errorMessage } from '$lib/session';
  import { goto } from '$app/navigation';
  import {
    launchLabels,
    checksComplete,
    canSaveCheck,
    type LaunchCheck,
  } from '$lib/payment-launch';
  import { describeDiff, payTypeLabels, reconcileSummary, yen } from '$lib/payments-admin';
  import type { PageData } from './$types';
  export let data: PageData;
  let items: LaunchCheck[] = structuredClone(data.items);
  let enabled = data.enabled;
  let busy = false;
  let error = '';
  let message = '';

  async function save(row: LaunchCheck) {
    if (busy || !canSaveCheck(row.note, row.checked, enabled)) return;
    busy = true;
    error = '';
    message = '';
    try {
      const result = await request<{ items: LaunchCheck[] }>(
        '/admin/v1/payments/launch-checks/' + row.item,
        'PUT',
        { checked: row.checked, note: row.note },
      );
      items = result.items;
      message = '確認項目を保存しました';
    } catch (e) {
      error = errorMessage(e);
    } finally {
      busy = false;
    }
  }
</script>

<h1>売上</h1>
<section class="card">
  <h2>売上（日本時間）</h2>
  <label
    >まとめ方
    <select
      value={data.group}
      on:change={(e) => goto('/admin/sales?group=' + e.currentTarget.value)}
    >
      <option value="day">日ごと</option>
      <option value="month">月ごと</option>
    </select>
  </label>
  <a
    href={'/admin/v1/payments/sales?' + (data.query ? data.query + '&' : '') + 'format=csv'}
    download>CSV で出す</a
  >
  {#if data.sales.length === 0}<p>この期間の売上はありません。</p>{/if}
  <table>
    <thead>
      <tr><th>期間</th><th>件数</th><th>売上</th><th>返金</th><th>支払い方法ごと</th></tr>
    </thead>
    <tbody>
      {#each data.sales as row (row.period)}
        <tr>
          <td>{row.period}</td>
          <td>{row.count}</td>
          <td>{yen(row.gross_jpy)}</td>
          <td>{yen(row.refunded_jpy)}</td>
          <td>
            {Object.entries(row.by_method)
              .map(([m, v]) => (payTypeLabels[m] ?? m) + ' ' + yen(v))
              .join('・')}
          </td>
        </tr>
      {/each}
    </tbody>
  </table>
</section>
<section class="card">
  <h2>毎日の突き合わせ（fincode と注文）</h2>
  <p>差があっても自動では直しません。注文の画面で fincode に聞き直してください。</p>
  {#if data.reconciliations.length === 0}<p>まだ突き合わせていません。</p>{/if}
  {#each data.reconciliations as r (r.day)}
    <details open={r.diffs.length > 0}>
      <summary>{reconcileSummary(r)}</summary>
      <ul>
        {#each r.diffs as d (d.fincode_order_id)}<li>{describeDiff(d)}</li>{/each}
      </ul>
    </details>
  {/each}
</section>
<section class="card">
  <h2>課金開始前の確認</h2>
  <p>運営者が実際に確認した項目だけ記録してください。変更にはTOTPが必要です。</p>
  <p>課金：{enabled ? '有効' : '停止中'}</p>
  {#if error}<p role="alert">{error}</p>{/if}
  {#if message}<p role="status">{message}</p>{/if}
  {#each items as row (row.item)}
    <article>
      <label>
        <input type="checkbox" bind:checked={row.checked} disabled={busy || enabled} />
        {launchLabels[row.item]}
      </label>
      <label>
        確認内容・メモ（必須）
        <textarea bind:value={row.note} maxlength="200" disabled={busy}></textarea>
      </label>
      {#if row.checked_at}<p>記録日時：{row.checked_at}</p>{/if}
      <button
        disabled={busy || !canSaveCheck(row.note, row.checked, enabled)}
        on:click={() => save(row)}>確認を保存</button
      >
    </article>
  {/each}
  <p>{checksComplete(items) ? '3項目が揃っています' : '未確認の項目があります'}</p>
  <p>この画面から課金は開始しません。</p>
</section>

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
  article {
    padding: 16px 0;
    border-bottom: 1px solid var(--c-line);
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
