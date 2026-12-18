<script lang="ts">
  import { request, errorMessage } from '$lib/session';
  import { launchLabels, checksComplete, canSaveCheck, type LaunchCheck } from '$lib/payment-launch';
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
