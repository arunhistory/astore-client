<script lang="ts">
  import { timeLabel, osLabel } from '$lib/format';
  import StatusPill from '$lib/ui/StatusPill.svelte';
  import type { PageData } from './$types';
  export let data: PageData;
</script>

<h1>ダッシュボード</h1>
<div class="cards">
  <article>
    <h2>今日の取得数</h2>
    <p>{data.result.today.acquires}</p>
  </article>
  <article>
    <h2>ダウンロード数</h2>
    <p>{data.result.today.downloads}</p>
  </article>
  <article>
    <h2>混雑</h2>
    <p>{data.result.today.busy}</p>
  </article>
  <article>
    <h2>新規登録</h2>
    <p>{data.result.today.signups}</p>
  </article>
  <article>
    <h2>未対応チケット</h2>
    <p>{data.result.open_tickets}</p>
    <a href="/admin/tickets">確認</a>
  </article>
  <article>
    <h2>サーバー状態</h2>
    <a href="/admin/server">詳細</a>
  </article>
</div>
<h2>データセーフティ未入力の公開製品</h2>
{#each data.result.missing_data_safety ?? [] as app (app.id)}
  <p><a href={'/admin/apps/' + app.id}>{app.name}</a>：未入力</p>
{:else}<p>未入力の製品なし</p>{/each}
<h2>警告</h2>
{#each data.result.alerts as alert, i (i)}<article>
    <p>{alert.level} / {timeLabel(alert.at)}</p>
    <p>{alert.message}</p>
  </article>
{:else}<p>警告なし</p>{/each}
<h2>公開処理中</h2>
{#each data.result.releases_in_progress as release (release.release_id)}<p>
    {release.app_slug} / {osLabel(release.platform)} / <StatusPill status={release.state} /> / {release.rollout_percent}%
  </p>{/each}
