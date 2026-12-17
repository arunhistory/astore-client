<script lang="ts">
  import AppIcon from '$lib/ui/AppIcon.svelte';
  import StatsRow from '$lib/ui/StatsRow.svelte';
  import OsBadge from '$lib/ui/OsBadge.svelte';
  import ScreenshotStrip from '$lib/ui/ScreenshotStrip.svelte';
  import StatusPill from '$lib/ui/StatusPill.svelte';
  import Icon from '$lib/ui/Icon.svelte';
  import { ageLabel, sizeLabel, osLabel, dateLabel, priceLabel } from '$lib/format';
  import { goto } from '$app/navigation';
  import { downloadFile, minOS } from '$lib/build';
  import { detectOS } from '$lib/model';
  import { ApiError, json } from '$lib/api';
  import { me, request, errorMessage } from '$lib/session';
  import Markdown from '$lib/Markdown.svelte';
  import Download from '$lib/Download.svelte';
  import StoreQR from '$lib/ui/StoreQR.svelte';
  import type { AppDetail, Build, ChangelogEntry, Page, Product } from '$lib/types';
  import type { PageData } from './$types';
  export let data: PageData;
  let detailOverride: { source: AppDetail; value: AppDetail } | null = null;
  let historyOverride: {
    source: AppDetail;
    items: ChangelogEntry[];
    cursor: string | null;
  } | null = null;
  $: app = detailOverride?.source === data.app ? detailOverride.value : data.app;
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
  let busy = false;
  let error = '';
  const preferred = detectOS(navigator.userAgent);
  async function reload(platform: Build['platform']) {
    const source = data.app;
    const value = await request<AppDetail>('/v1/apps/' + app.slug);
    if (source !== data.app) return undefined;
    detailOverride = { source, value };
    return value.builds.find((b) => b.platform === platform);
  }
  async function acquire(product: Product) {
    if (!$me) {
      await goto('/login?return_to=' + encodeURIComponent('/apps/' + app.slug));
      return;
    }
    if (busy) return;
    busy = true;
    error = '';
    try {
      await request('/v1/acquire', json('POST', { product_id: product.id }));
      await reload(product.platforms[0]);
    } catch (e) {
      if (e instanceof ApiError && e.detail.code === 'profile_required') {
        await goto('/account/profile?return_to=' + encodeURIComponent('/apps/' + app.slug));
      } else error = errorMessage(e);
    } finally {
      busy = false;
    }
  }
  let preregistered = false;
  let registrationKey = '';
  $: if (app && registrationKey !== `${$me?.id ?? ''}:${app.slug}`) {
    registrationKey = `${$me?.id ?? ''}:${app.slug}`;
    preregistered = false;
    if ($me && app.status === 'coming_soon') void loadRegistration(registrationKey, app.slug);
  }
  async function loadRegistration(key: string, slug: string) {
    try {
      const data = await request<{ items: Array<{ app: { slug: string } }> }>('/v1/preregistrations');
      if (registrationKey === key) preregistered = data.items.some((item) => item.app.slug === slug);
    } catch (e) {
      if (registrationKey === key) error = errorMessage(e);
    }
  }
  async function preregister() {
    if (!$me) {
      await goto('/login?return_to=' + encodeURIComponent('/apps/' + app.slug));
      return;
    }
    if (busy) return;
    busy = true;
    error = '';
    try {
      await request('/v1/preregistrations/' + app.slug,
        preregistered ? { method: 'DELETE' } : json('PUT', { android_action: 'notify' }));
      preregistered = !preregistered;
    } catch (e) {
      error = errorMessage(e);
    } finally {
      busy = false;
    }
  }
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
  <div class="section-heading">
    <a class="icon-link" href="/apps" aria-label="戻る"><Icon name="back" /></a>
    <button class="button soft" type="button" on:click={share} aria-label="共有">
      <Icon name="share" />
    </button>
  </div>
  <div class="detail-title">
    <AppIcon {app} size={84} />
    <div>
      <h1>{app.name}</h1>
      <p>ある〜ん · {genreName}</p>
      <p>{app.summary}</p>
    </div>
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
    <button class="button primary" disabled={busy} on:click={preregister}>
      {preregistered ? '事前登録を解除' : '発売通知を事前登録'}
    </button>
    <a href="/me/lists">事前登録一覧</a>
  {:else}
  <div class="download-actions">
    {#each app.products as product (product.id)}
      {#if (!$me || !product.owned) && builds.some((build) => build.platform === 'windows' && product.platforms.includes(build.platform) && downloadFile(build))}
        <div>
          {#if app.products.length > 1}<p>{product.name}</p>{/if}
          {#if !$me || product.kind === 'free'}
            <button class="button primary lg" disabled={busy} on:click={() => acquire(product)}>
              入手する
            </button>
          {:else}
            <button disabled>{priceLabel(product.price_jpy)} で購入（後日対応）</button>
          {/if}
        </div>
      {/if}
    {/each}
    {#each builds as build (build.platform)}
      {#if build.status === 'halted'}
        <div>
          <OsBadge platform={build.platform} />
          <button disabled> 現在配信を停止しています </button>
        </div>
      {:else if build.platform === 'windows' && downloadFile(build) && $me && app.products.some((product) => product.owned && product.platforms.includes(build.platform))}
        <div>
          <OsBadge platform={build.platform} />
          <Download
            {build}
            secondary={build.platform !== primary?.platform}
            reload={() => reload(build.platform)}
          />
        </div>
      {/if}
    {/each}
  </div>
  {/if}
  <ScreenshotStrip media={app.media} name={app.name} />
  <h2>このアプリについて</h2>
  <Markdown body={app.description_md} />
  <h2>データセーフティ</h2>
  {#if app.data_safety}
    <p>収集する情報：{app.data_safety.collects.map((x) => ({
      none: 'なし', account_token: 'アカウントトークン', crash_reports: 'クラッシュレポート',
      game_services: 'ゲームサービス', other: 'その他'
    }[x])).join('、')}</p>
    {#if app.data_safety.collects_other}<p>{app.data_safety.collects_other}</p>{/if}
    <p>通信：{app.data_safety.network ? 'あり' : 'なし'}／広告：{app.data_safety.ads ? 'あり' : 'なし'}</p>
  {:else}<p>準備中</p>{/if}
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
          <StoreQR compact />
        {/if}
      </div>
    {/each}
  </section>
  <h2>サポート</h2>
  {#if app.help_url}<p><a href={app.help_url}>アプリのヘルプ</a></p>{/if}
  <p><a href="/contact">不具合報告</a></p>
  <p><a href="/legal/license">ライセンス規約</a></p>
</div>
