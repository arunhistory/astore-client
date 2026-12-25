<script lang="ts">
  import AppIcon from '$lib/ui/AppIcon.svelte';
  import StatsRow from '$lib/ui/StatsRow.svelte';
  import OsBadge from '$lib/ui/OsBadge.svelte';
  import ScreenshotStrip from '$lib/ui/ScreenshotStrip.svelte';
  import StatusPill from '$lib/ui/StatusPill.svelte';
  import Icon from '$lib/ui/Icon.svelte';
  import { ageLabel, sizeLabel, osLabel, dateLabel } from '$lib/format';
  import { openProduct } from '$lib/platform';
  import { displayConfig } from '$lib/driven';
  import Launcher from '$lib/ui/Launcher.svelte';
  import ProductLists from '$lib/ui/ProductLists.svelte';
  import Reviews from '$lib/ui/Reviews.svelte';
  import { downloadFile, minOS } from '$lib/build';
  import { detectOS } from '$lib/model';
  import { me, request, errorMessage } from '$lib/session';
  import Markdown from '$lib/Markdown.svelte';
  import StoreQR from '$lib/ui/StoreQR.svelte';
  import type { AppDetail, ChangelogEntry, Page } from '$lib/types';
  import type { PageData } from './$types';
  export let data: PageData;
  let historyOverride: {
    source: AppDetail;
    items: ChangelogEntry[];
    cursor: string | null;
  } | null = null;
  $: app = data.app;
  $: links = openProduct(app.slug);
  // 「未対応」の行だけの OS にはボタンを出さない（20 §2.2）。
  $: offers = (['android', 'windows'] as const).filter(
    (os) =>
      !!app.platforms?.includes(os) || builds.some((b) => b.platform === os && b.status !== 'none'),
  );
  $: history = historyOverride?.source === data.app ? historyOverride.items : app.changelog;
  $: cursor = historyOverride?.source === data.app ? historyOverride.cursor : undefined;
  $: genreName = data.genres.find((genre) => genre.id === app.genre)?.name ?? '不明なジャンル';
  $: builds = app.builds
    .filter((b) => b.platform === 'android' || b.platform === 'windows')
    .sort(
      (a, b) =>
        Number(!!downloadFile(b)) - Number(!!downloadFile(a)) ||
        Number(b.platform === preferred) - Number(a.platform === preferred),
    );
  $: primary = builds.find((build) => downloadFile(build)) ?? builds[0];
  let loadingHistory = false;
  let error = '';
  const preferred = detectOS(navigator.userAgent);
  async function more() {
    if (loadingHistory) return;
    loadingHistory = true;
    const source = data.app;
    try {
      const result = await request<Page<ChangelogEntry>>(
        '/v1/apps/' + app.slug + '/changelog?' + new URLSearchParams(cursor ? { cursor } : {}),
      );
      if (source !== data.app) return;
      const keys = new Set(history.map((x) => x.platform + ':' + x.version_name));
      const items = [
        ...history,
        ...result.items.filter((x) => !keys.has(x.platform + ':' + x.version_name)),
      ];
      historyOverride = { source, items, cursor: result.next_cursor };
    } catch (e) {
      error = errorMessage(e);
    } finally {
      loadingHistory = false;
    }
  }

  async function share() {
    try {
      if (navigator.share) await navigator.share({ title: app.name, url: location.href });
      else await navigator.clipboard.writeText(location.href);
    } catch (e) {
      if (!(e instanceof DOMException && e.name === 'AbortError')) error = errorMessage(e);
    }
  }
</script>

<div class="detail-page">
  <div class="detail-title">
    <AppIcon {app} size={96} />
    <div>
      <h1>{app.name}</h1>
      <p class="detail-maker">ある〜ん · {genreName}</p>
      <p>{app.summary}</p>
    </div>
    <button class="button soft detail-share" type="button" on:click={share} aria-label="共有">
      <Icon name="share" />
    </button>
  </div>
  <StatsRow
    items={[
      { label: 'サイズ', value: sizeLabel(downloadFile(primary)?.size_bytes) },
      { label: '年齢区分', value: ageLabel(app.age_rating) },
      { label: 'バージョン', value: primary?.version_name ?? '—' },
    ]}
  />
  {#if error}<p role="alert" class="error">{error}</p>{/if}
  {#if preferred !== 'unknown' && !app.builds.some((b) => b.platform === preferred && downloadFile(b))}
    <p>この端末（{osLabel(preferred)}）向けの版はありません</p>
  {/if}
  {#if app.status === 'coming_soon'}
    <p>発売予定：{app.release_date_text ?? '未定'}</p>
    {#if app.preregistration_band}<p>{app.preregistration_band}人以上が事前登録</p>{/if}
  {/if}
  {#if links}
    <div class="download-actions">
      {#if offers.includes('android')}
        <a class="button primary" href={links.android}>Android アプリで開く</a>
      {/if}
      {#if offers.includes('windows')}
        <a class="button outline" href={links.windows} rel="external">ランチャーで開く</a>
        <Launcher />
      {/if}
    </div>
    {#key [$me?.id ?? '', app.slug, app.status].join(':')}
      {#if app.status !== 'draft'}
        <div class="detail-lists">
          <ProductLists slug={app.slug} upcoming={app.status === 'coming_soon'} />
        </div>
      {/if}
    {/key}
  {/if}
  <ScreenshotStrip media={app.media} name={app.name} />
  <h2>このアプリについて</h2>
  <Markdown body={app.description_md} />
  <h2>データセーフティ</h2>
  {#if app.data_safety}
    <p>
      収集する情報：{app.data_safety.collects
        .map(
          (x) =>
            ({
              none: 'なし',
              account_token: 'アカウントトークン',
              crash_reports: 'クラッシュレポート',
              game_services: 'ゲームサービス',
              other: 'その他',
            })[x],
        )
        .join('、')}
    </p>
    {#if app.data_safety.collects_other}<p>{app.data_safety.collects_other}</p>{/if}
    <p>
      通信：{app.data_safety.network ? 'あり' : 'なし'}／広告：{app.data_safety.ads
        ? 'あり'
        : 'なし'}
    </p>
  {:else}<p>準備中</p>{/if}
  {#if links}
    {#key [$me?.id ?? '', app.slug, app.status].join(':')}
      {#if app.status === 'published' && $displayConfig.reviews?.enabled !== false}
        <Reviews slug={app.slug} />
      {/if}
    {/key}
  {/if}
  <h2>新機能</h2>
  {#each history as entry (entry.platform + ':' + entry.version_name)}
    <article>
      <h3>{entry.version_name} / {osLabel(entry.platform)}</h3>
      <p>{dateLabel(entry.released_at)}</p>
      <Markdown body={entry.body} />
    </article>
  {/each}
  {#if cursor !== null}<button class="button soft" disabled={loadingHistory} on:click={more}
      >もっと見る</button
    >{/if}
  <section aria-labelledby="os-info-heading">
    <h2 id="os-info-heading">OS 別の情報</h2>
    {#each builds as build (build.platform)}
      <div class="os-info-row">
        <details>
          <summary
            ><OsBadge platform={build.platform} />
            <StatusPill
              status={build.status}
              label={build.status === 'available'
                ? '入手可'
                : build.status === 'halted'
                  ? '配信停止'
                  : '未対応'}
            />
            {minOS(build)} · {sizeLabel(downloadFile(build)?.size_bytes)} · {dateLabel(
              build.updated_at,
            )}
          </summary>
          <p>必要な権限 {build.permissions.join('、') || 'なし'}</p>
          <p>配信区分：{build.channel ?? '—'}</p>
          <p>SHA-256: <code>{downloadFile(build)?.sha256 ?? '—'}</code></p>
        </details>
        {#if build.platform === 'android' && build.status !== 'halted' && downloadFile(build)}
          {#if links}
            {#key links.android}<StoreQR compact path={links.android} />{/key}
          {/if}
        {/if}
      </div>
    {/each}
  </section>
  <h2>サポート</h2>
  <p class="detail-support">
    {#if app.help_url}<a href={app.help_url}>アプリのヘルプ</a>{/if}
    <a href="/contact">不具合報告</a>
    <a href="/legal/license">ライセンス規約</a>
  </p>
</div>
