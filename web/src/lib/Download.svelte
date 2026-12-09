<script lang="ts">
  import { ApiError, issueDownload } from './api';
  import { errorMessage, request } from './session';
  import type { Build } from './types';
  export let build: Build;
  export let secondary = false;
  export let reload: () => Promise<Build | undefined>;
  let busy = false;
  let error = '';
  async function download() {
    if (busy || !build.release_file_id) return;
    busy = true;
    error = '';
    try {
      let ticket;
      try {
        ticket = await issueDownload(build.release_file_id, request);
      } catch (e) {
        if (!(e instanceof ApiError) || e.detail.code !== 'not_current') throw e;
        const next = await reload();
        if (!next?.release_file_id || next.status !== 'available')
          throw Error('配信状況が変わりました');
        ticket = await issueDownload(next.release_file_id, request);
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

<button
  class={secondary ? 'button outline' : 'button primary lg'}
  disabled={busy || !build.release_file_id}
  on:click={download}
>
  ダウンロード（{build.platform === 'android' ? 'Android' : 'Windows'}）
</button>
{#if error}<p role="alert" class="error">{error}</p>{/if}
{#if build.platform === 'android'}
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
