<script lang="ts">
  import { ApiError, issueDownload } from './api';
  import { errorMessage, request } from './session';
  import { downloadFile, downloadLabel } from './build';
  import type { Build } from './types';
  export let build: Build;
  export let secondary = false;
  export let reload: () => Promise<Build | undefined>;
  $: file = downloadFile(build);
  let busy = false;
  let error = '';
  async function download() {
    if (busy || !file || build.platform !== 'windows') return;
    const platform = build.platform;
    busy = true;
    error = '';
    try {
      let ticket;
      try {
        ticket = await issueDownload(file.release_file_id, request);
      } catch (e) {
        if (!(e instanceof ApiError) || e.detail.code !== 'not_current') throw e;
        const next = await reload();
        const replacement = downloadFile(next);
        if (!replacement || next?.platform !== platform) throw Error('配信状況が変わりました');
        ticket = await issueDownload(replacement.release_file_id, request);
      }
      if (import.meta.env.MODE === 'mock') {
        const { saveMockDownload } = await import('../mocks/navigation');
        await saveMockDownload(ticket);
        return;
      }
      const link = document.createElement('a');
      link.href = ticket.url;
      link.download = ticket.filename;
      document.body.append(link);
      link.click();
      link.remove();
    } catch (e) {
      error = errorMessage(e);
    } finally {
      busy = false;
    }
  }
</script>

{#if build.platform === 'windows'}
<button
  class={secondary ? 'button outline' : 'button primary lg download-primary'}
  disabled={busy || !file}
  on:click={download}
>
  {downloadLabel(build.platform)}
</button>
{#if error}<p role="alert" class="error">{error}</p>{/if}
{#if false}
  <details>
    <summary>Android インストール手順</summary>
    <p>
      信頼できる配布元であることを確認し、
      必要な場合だけブラウザに「不明なアプリのインストール」を許可してください。
      インストール後は許可を解除してください。
    </p>
  </details>
{:else}
  <details>
    <summary>Windows SmartScreen</summary>
    <p>配布元とSHA-256を確認し、 信頼できる場合のみ「詳細情報」から「実行」を選択してください。</p>
  </details>
{/if}

{/if}
