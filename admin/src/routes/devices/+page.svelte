<script lang="ts">
  import { request, errorMessage } from '$lib/session';
  import { timeLabel } from '$lib/format';
  import type { AdminDevice } from '$lib/adminDevices';
  import type { PageData } from './$types';
  export let data: PageData;
  let rows = data.result.items;
  let selected: AdminDevice | null = null;
  let busy = false;
  let error = '';
  let message = '';

  async function revoke() {
    if (busy || !selected || selected.revoked_at) return;
    const target = selected;
    busy = true;
    error = '';
    try {
      await request<void>(
        '/admin/v1/devices/' + encodeURIComponent(target.fingerprint) + '/revoke',
        'POST',
      );
      selected = null;
      message = '端末の鍵を失効しました。';
      if (target.current) {
        message += 'この端末は以後管理画面を利用できません。';
        rows = rows.map((row) =>
          row.fingerprint === target.fingerprint
            ? { ...row, revoked_at: new Date().toISOString() }
            : row,
        );
      } else {
        rows = (await request<{ items: AdminDevice[] }>('/admin/v1/devices')).items;
      }
    } catch (e) {
      error = errorMessage(e);
    } finally {
      busy = false;
    }
  }
</script>

<h1>管理端末</h1>
<p>鍵単位で管理します。失効すると、その鍵の新旧すべての証明書が利用できなくなります。</p>
{#if error}<p role="alert">{error}</p>{/if}
{#if message}<p role="status">{message}</p>{/if}
{#each rows as row (row.fingerprint)}
  <article>
    <h2>{row.label}{row.current ? '（この端末）' : ''}</h2>
    <p>鍵の指紋：<code>{row.fingerprint}</code></p>
    <p>最新の証明書の期限：{timeLabel(row.not_after)}</p>
    {#if row.revoked_at}
      <p>失効済み：{timeLabel(row.revoked_at)}</p>
    {:else}
      <button disabled={busy || selected !== null} on:click={() => (selected = row)}>失効</button>
    {/if}
  </article>
{/each}
{#if selected}
  <section>
    <p>
      {selected.label} の鍵を失効します。{selected.current
        ? 'この端末から管理できなくなります。'
        : ''}
    </p>
    <button disabled={busy} on:click={revoke}>失効を確定</button>
    <button disabled={busy} on:click={() => (selected = null)}>キャンセル</button>
  </section>
{/if}
