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
{#if data.result.needs}
  <h2>手が要るもの</h2>
  <div class="cards">
    <article>
      <h2>アカウント復旧の申請</h2>
      <p>{data.result.needs.recoveries}</p>
      <a href="/admin/recoveries">確認</a>
    </article>
    <article>
      <h2>異議申し立て</h2>
      <p>{data.result.needs.appeals}</p>
      <a href="/admin/tickets">確認</a>
    </article>
    <article>
      <h2>期限が近い問い合わせ（3日以内）</h2>
      <p>{data.result.needs.due_soon}</p>
      <a href="/admin/tickets">確認</a>
    </article>
    <article>
      <h2>データセーフティ未入力</h2>
      <p>{(data.result.missing_data_safety ?? []).length}</p>
    </article>
    <article>
      <h2>アイコン未登録</h2>
      <p>{(data.result.missing_icon ?? []).length}</p>
      {#each data.result.missing_icon ?? [] as app (app.id)}<a href={'/admin/apps/' + app.id}
          >{app.name}</a
        >{/each}
    </article>
  </div>
{/if}
{#if data.result.usage}
  <h2>使っている人</h2>
  <div class="desktop-table surface-card">
    <table>
      <thead><tr><th></th><th>Android</th><th>Windows</th></tr></thead>
      <tbody>
        <tr
          ><td>今日</td><td>{data.result.usage.day.android}</td><td
            >{data.result.usage.day.windows}</td
          ></tr
        >
        <tr
          ><td>7日</td><td>{data.result.usage.week.android}</td><td
            >{data.result.usage.week.windows}</td
          ></tr
        >
        <tr
          ><td>30日</td><td>{data.result.usage.month.android}</td><td
            >{data.result.usage.month.windows}</td
          ></tr
        >
      </tbody>
    </table>
  </div>
  <div class="mobile-records">
    <p>
      今日 Android {data.result.usage.day.android} / Windows {data.result.usage.day.windows}
    </p>
    <p>
      7日 Android {data.result.usage.week.android} / Windows {data.result.usage.week.windows}
    </p>
    <p>
      30日 Android {data.result.usage.month.android} / Windows {data.result.usage.month.windows}
    </p>
  </div>
{/if}
<div class="cards">
  {#if data.result.week}
    <article>
      <h2>新規登録（7日）</h2>
      <p>{data.result.week.signups}</p>
    </article>
    <article>
      <h2>取得数（7日）</h2>
      <p>{data.result.week.acquires}</p>
    </article>
  {/if}
  {#if data.result.reviews}
    <article>
      <h2>レビュー</h2>
      <p>
        非公開 {data.result.reviews.held} / 要確認 {data.result.reviews.review} / 急ぎ {data.result
          .reviews.urgent}
      </p>
      <a href="/admin/reviews">確認</a>
    </article>
  {/if}
  {#if data.result.crashes}
    <article>
      <h2>クラッシュ（24時間）</h2>
      <p>新しい種類 {data.result.crashes.new_groups} / 件数 {data.result.crashes.reports}</p>
      <a href="/admin/crashes">確認</a>
    </article>
  {/if}
  {#if data.result.launcher_catalog}
    <article>
      <h2>ランチャーの品ぞろえ</h2>
      <p>{data.result.launcher_catalog.count} / {data.result.launcher_catalog.required} 本</p>
      <a href="/admin/launcher">確認</a>
    </article>
  {/if}
  {#if data.result.ops}
    <article>
      <h2>運営の点検</h2>
      <p>
        復元の練習：{data.result.ops.restore_drill
          ? (data.result.ops.restore_drill.ok ? '成功' : '失敗') +
            ' ' +
            timeLabel(data.result.ops.restore_drill.at)
          : '記録なし'}
      </p>
      <p>
        ステージング：{data.result.ops.staging
          ? (data.result.ops.staging.ok ? '成功' : '失敗') +
            ' ' +
            timeLabel(data.result.ops.staging.at)
          : '記録なし'}
      </p>
      <a href="/admin/ops">確認</a>
    </article>
  {/if}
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
