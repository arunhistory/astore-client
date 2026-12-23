<script lang="ts">
  import { invalidateAll } from '$app/navigation';
  import { request, errorMessage } from '$lib/session';
  import { segment } from '$lib/api';
  import type { PageData } from './$types';
  export let data: PageData;
  let busy = false;
  let error = '';
  async function change(action: 'close' | 'reopen') {
    busy = true;
    error = '';
    try {
      await request(
        '/admin/v1/crash-groups/' + segment(data.group.fingerprint) + '/' + action,
        'POST',
      );
      await invalidateAll();
    } catch (e) {
      error = errorMessage(e);
    } finally {
      busy = false;
    }
  }
</script>

<p><a href="/admin/crashes">一覧へ戻る</a></p>
<h1>{data.group.app_name} のクラッシュ</h1>
{#if error}<p role="alert">{error}</p>{/if}
<p>
  状態：{data.group.status === 'open' ? '開いている' : '閉じた'}・全体 {data.group.count} 件・直近 7
  日
  {data.group.count_7d} 件
</p>
<p>
  最初 {new Date(data.group.first_seen).toLocaleString('ja-JP')}・最後
  {new Date(data.group.last_seen).toLocaleString('ja-JP')}
</p>
{#if data.group.status === 'open'}
  <button disabled={busy} on:click={() => change('close')}>閉じる</button>
{:else}
  <button disabled={busy} on:click={() => change('reopen')}>開き直す</button>
{/if}
<h2>例のスタック</h2>
<pre>{data.group.sample_stack ?? ''}</pre>
<div class="grid">
  <section>
    <h2>版ごと</h2>
    <ul>
      {#each data.by_version ?? [] as c (c.key)}<li>{c.key}：{c.count} 件</li>{/each}
    </ul>
  </section>
  <section>
    <h2>OS ごと</h2>
    <ul>
      {#each data.by_os ?? [] as c (c.key)}<li>{c.key}：{c.count} 件</li>{/each}
    </ul>
  </section>
</div>

<style>
  pre {
    white-space: pre-wrap;
    overflow-wrap: anywhere;
    background: var(--c-surface, #f6f6f6);
    padding: 12px;
  }
  .grid {
    display: grid;
    grid-template-columns: repeat(auto-fit, minmax(240px, 1fr));
    gap: 16px;
  }
</style>
