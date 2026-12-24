<script lang="ts">
  import { timeLabel } from '$lib/format';
  import { request, errorMessage } from '$lib/session';
  import { validReason } from '$lib/model';
  import { invalidateAll } from '$app/navigation';
  import type { DormantUser } from '$lib/types';
  import type { PageData } from './$types';
  export let data: PageData;
  let reason = '';
  let busy = false;
  let error = '';
  let message = '';
  function blocked(row: DormantUser) {
    const f = row.flags;
    const why = [
      f.family && '家族',
      f.suspended && '停止中',
      f.open_case && '片付いていない件',
    ].filter(Boolean);
    return why.length ? why.join('・') : '';
  }
  async function notify(row: DormantUser) {
    if (busy || !validReason(reason)) return;
    if (!confirm(row.display_name + ' さんに「3か月後に消す」知らせを送りますか？')) return;
    busy = true;
    error = '';
    try {
      await request('/admin/v1/users/' + row.id + '/dormant-notice', 'POST', { reason });
      message = '知らせを送りました';
      await invalidateAll();
    } catch (e) {
      error = errorMessage(e);
    } finally {
      busy = false;
    }
  }
</script>

<h1>長く使われていないアカウント</h1>
<p>
  知らせを送ると、3か月後に消す日が決まります。家族・停止中・片付いていない件があるものは送れません。
</p>
{#if error}<p role="alert">{error}</p>{/if}
{#if message}<p role="status">{message}</p>{/if}
<label>知らせる理由<input bind:value={reason} /></label>
{#each data.items as row (row.id)}
  <article class="surface-card">
    <h2><a href={'/admin/users/' + row.id}>{row.display_name}</a></h2>
    <p>
      最後に使った日：{row.last_used_at ? timeLabel(row.last_used_at) : '記録なし'} / 消す日：{row.dormant_delete_on ??
        '未定'}
    </p>
    {#if blocked(row)}<p>送れない：{blocked(row)}</p>{/if}
    <button
      disabled={busy || !validReason(reason) || !!row.dormant_delete_on || !!blocked(row)}
      on:click={() => notify(row)}>知らせを送る</button
    >
  </article>
{:else}<p>該当するアカウントはありません</p>{/each}
