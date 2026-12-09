<script lang="ts">
  import { osLabel } from './format';
  import { request, errorMessage } from './session';
  import type { AdminApp, Platform } from './types';
  export let app: AdminApp;
  let icon: FileList;
  let images: FileList;
  let platform: Platform | '';
  let video = '';
  let error = '';
  let busy = false;
  async function send(path: string, method: string, body?: unknown) {
    if (busy) return;
    busy = true;
    error = '';
    try {
      app = await request<AdminApp>('/admin/v1/apps/' + app.id + path, method, body);
    } catch (e) {
      error = errorMessage(e);
    } finally {
      busy = false;
    }
  }
  function upload(path: string, files: FileList, withPlatform = false) {
    const file = files?.[0];
    if (!file) return;
    const body = new FormData();
    body.set('file', file);
    if (withPlatform && platform) body.set('platform', platform);
    return send(path, 'POST', body);
  }
  function reorder(index: number, delta: number) {
    const ids = app.media.map((m) => m.id);
    const target = index + delta;
    if (target < 0 || target >= ids.length) return;
    [ids[index], ids[target]] = [ids[target], ids[index]];
    return send('/media/order', 'PATCH', { ids });
  }
</script>

<section>
  <h2>メディア</h2>
  {#if error}<p role="alert">{error}</p>{/if}
  {#if app.icon_url}<img src={app.icon_url} alt={app.name + 'のアイコン'} />{/if}
  <label
    >アイコン画像<input
      type="file"
      accept="image/png,image/jpeg,image/webp"
      bind:files={icon}
    /></label
  >
  <button disabled={busy || !icon?.length} on:click={() => upload('/icon', icon)}
    >アイコン更新</button
  >
  {#each app.media as media, i (media.id)}
    <article>
      <p>{media.kind} / {media.platform ? osLabel(media.platform) : '共通'}</p>
      {#if media.kind === 'screenshot'}<img src={media.url} alt={app.name + 'の画像'} />{:else}<p>
          {media.url}
        </p>{/if}
      <button disabled={busy || i === 0} on:click={() => reorder(i, -1)}>上へ</button>
      <button disabled={busy || i === app.media.length - 1} on:click={() => reorder(i, 1)}
        >下へ</button
      >
      <button disabled={busy} on:click={() => send('/media/' + media.id, 'DELETE')}>削除</button>
    </article>
  {/each}
  <label
    >スクリーンショット<input
      type="file"
      accept="image/png,image/jpeg,image/webp"
      bind:files={images}
    /></label
  >
  <label
    >OS<select bind:value={platform}
      ><option value="">共通</option><option value="android">Android</option><option value="windows"
        >Windows</option
      ></select
    ></label
  >
  <button disabled={busy || !images?.length} on:click={() => upload('/media', images, true)}
    >画像追加</button
  >
  <label>動画URL<input type="url" bind:value={video} /></label>
  <button
    disabled={busy || !/^https:\/\/www\.youtube-nocookie\.com\/embed\/[\w-]+$/.test(video)}
    on:click={() => send('/media', 'POST', { kind: 'video', url: video })}>動画追加</button
  >
</section>
