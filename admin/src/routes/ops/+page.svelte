<script lang="ts">
  import { invalidateAll } from '$app/navigation';
  import { request, errorMessage } from '$lib/session';
  import { opsKinds, opsRecordValid } from '$lib/wp30';
  import type { PageData } from './$types';
  export let data: PageData;
  let kind = '';
  let ok: boolean | null = null;
  let detail = '';
  let busy = false;
  let error = '';
  let message = '';
  const label = (id: string) => opsKinds.find((k) => k.id === id)?.label ?? id;
  $: lastDrill = data.items.find((r) => r.kind === 'restore_drill');

  async function add() {
    if (busy || !opsRecordValid(kind, detail, ok)) return;
    busy = true;
    error = '';
    message = '';
    try {
      await request('/admin/v1/ops-records', 'POST', { kind, ok, detail: detail.trim() });
      message = '記録しました';
      kind = '';
      ok = null;
      detail = '';
      await invalidateAll();
    } catch (e) {
      error = errorMessage(e);
    } finally {
      busy = false;
    }
  }
</script>

<h1>運営の点検</h1>
<section class="card">
  <h2>最後の復元の練習</h2>
  {#if lastDrill}
    <p>
      {new Date(lastDrill.created_at).toLocaleString('ja-JP')}：{lastDrill.ok
        ? '問題なし'
        : '問題あり'}
      （{lastDrill.detail}）
    </p>
  {:else}
    <p>まだ記録がありません。</p>
  {/if}
</section>
<form class="card" on:submit|preventDefault={add}>
  <h2>手で行った作業を記録する</h2>
  <p>記録には TOTP の確認があります。</p>
  {#if error}<p role="alert">{error}</p>{/if}
  {#if message}<p role="status">{message}</p>{/if}
  <label
    >種類
    <select bind:value={kind}>
      <option value="">選んでください</option>
      {#each opsKinds as k (k.id)}<option value={k.id}>{k.label}</option>{/each}
    </select>
  </label>
  <fieldset>
    <legend>結果</legend>
    <label><input type="radio" name="ok" value={true} bind:group={ok} /> 問題なし</label>
    <label><input type="radio" name="ok" value={false} bind:group={ok} /> 問題あり</label>
  </fieldset>
  <label>内容（必須）<textarea bind:value={detail} maxlength="1000"></textarea></label>
  <button disabled={busy || !opsRecordValid(kind, detail, ok)}>記録する</button>
</form>
<table>
  <thead><tr><th>日時</th><th>種類</th><th>結果</th><th>内容</th><th>記録した人</th></tr></thead>
  <tbody>
    {#each data.items as r (r.id)}
      <tr>
        <td>{new Date(r.created_at).toLocaleString('ja-JP')}</td>
        <td>{label(r.kind)}</td>
        <td>{r.ok ? '問題なし' : '問題あり'}</td>
        <td>{r.detail}</td>
        <td>{r.recorded_by}</td>
      </tr>
    {/each}
  </tbody>
</table>

<style>
  label {
    display: block;
    margin: 8px 0;
  }
  textarea {
    display: block;
    width: 100%;
    min-height: 64px;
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
