<script lang="ts">
  import { invalidateAll } from '$app/navigation';
  import { request, errorMessage } from '$lib/session';
  import { catalogStatus, validStoreUrl } from '$lib/wp30';
  import type { PageData } from './$types';
  export let data: PageData;
  let published = data.launcher.published;
  let storeUrl = data.launcher.store_url;
  let busy = false;
  let error = '';
  let message = '';
  $: enough = data.catalog.count >= data.catalog.required;
  $: genres = Object.entries(data.catalog.genres).sort((a, b) => b[1] - a[1]);

  async function save() {
    if (busy || !validStoreUrl(storeUrl) || (published && !enough)) return;
    busy = true;
    error = '';
    message = '';
    try {
      await request('/admin/v1/client-config', 'PUT', {
        windows_launcher: { published, store_url: storeUrl },
      });
      message = '保存しました';
      await invalidateAll();
    } catch (e) {
      error = errorMessage(e);
    } finally {
      busy = false;
    }
  }
</script>

<h1>ランチャー</h1>
<section class="card">
  <h2>品ぞろえ：{data.catalog.count} / {data.catalog.required} 本</h2>
  <p class="status">{catalogStatus(data.catalog.count, data.catalog.required)}</p>
  <p>
    公開中で、Windows
    の版が配信中の製品だけを数えます。同じシリーズばかりにならないよう、ジャンルの偏りも見てください。
  </p>
  <h3>ジャンルごと</h3>
  <ul>
    {#each genres as [genre, n] (genre)}<li>{genre}：{n} 本</li>{/each}
  </ul>
  <table>
    <thead><tr><th>製品</th><th>ジャンル</th><th>Windows の版</th></tr></thead>
    <tbody>
      {#each data.catalog.items as item (item.id)}
        <tr><td>{item.name}</td><td>{item.genre}</td><td>{item.version}</td></tr>
      {/each}
    </tbody>
  </table>
</section>
<section class="card">
  <h2>Microsoft Store の公開</h2>
  {#if error}<p role="alert">{error}</p>{/if}
  {#if message}<p role="status">{message}</p>{/if}
  <label>
    <input type="checkbox" bind:checked={published} disabled={busy || (!enough && !published)} />
    Web の Windows のボタンを Microsoft Store のランチャーのページへつなぐ
  </label>
  {#if !enough}<p>20 本そろうまで公開にはできません。</p>{/if}
  <label
    >Microsoft Store のページの URL
    <input bind:value={storeUrl} placeholder="https://apps.microsoft.com/detail/..." />
  </label>
  {#if !validStoreUrl(storeUrl)}<p class="field-error">
      apps.microsoft.com の URL を入れてください
    </p>{/if}
  <button disabled={busy || !validStoreUrl(storeUrl) || (published && !enough)} on:click={save}
    >保存</button
  >
</section>

<style>
  .status {
    font-size: 1.4em;
    font-weight: bold;
  }
  label {
    display: block;
    margin: 8px 0;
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
