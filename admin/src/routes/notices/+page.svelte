<script lang="ts">
  import { canSendNotice, noticeEmailInput } from '$lib/notice-mail';
  import { noticeLabel, timeLabel } from '$lib/format';
  import StatusPill from '$lib/ui/StatusPill.svelte';
  import { request, errorMessage } from '$lib/session';
  import type { AdminNotice, NoticeKind, Platform, Page } from '$lib/types';
  import type { PageData } from './$types';
  export let data: PageData;
  const noticeKinds = ['new', 'update', 'sale', 'incident', 'maintenance', 'important'];
  let rows = data.result;
  let id = '';
  let kind: NoticeKind = 'new';
  let title = '';
  let body = '';
  let appId = '';
  let platforms: Platform[] = [];
  let ownersOnly = false;
  let sendEmail = false;
  $: if (!canSendNotice(kind) || id) sendEmail = false;
  let publishAt = '';
  let busy = false;
  let error = '';
  function edit(row: AdminNotice) {
    id = row.id;
    sendEmail = false;
    kind = row.kind;
    title = row.title;
    body = row.body_md;
    appId = row.app_id ?? '';
    platforms = row.platforms ?? [];
    ownersOnly = row.owners_only;
    publishAt = new Date(row.publish_at).toISOString().slice(0, 16);
  }
  async function reload() {
    rows = await request<Page<AdminNotice>>('/admin/v1/notices');
  }
  async function save() {
    busy = true;
    error = '';
    try {
      await request('/admin/v1/notices' + (id ? '/' + id : ''), id ? 'PATCH' : 'POST', {
        kind,
        title,
        body_md: body,
        app_id: appId || null,
        platforms: platforms.length ? platforms : null,
        owners_only: ownersOnly,
        publish_at: new Date(publishAt + 'Z').toISOString(),
        ...noticeEmailInput(kind, sendEmail, !!id),
      });
      id = '';
      sendEmail = false;
      await reload();
    } catch (e) {
      error = errorMessage(e);
    } finally {
      busy = false;
    }
  }
  async function remove(id: string) {
    if (!confirm('お知らせを削除しますか？')) return;
    try {
      await request('/admin/v1/notices/' + id, 'DELETE');
      await reload();
    } catch (e) {
      error = errorMessage(e);
    }
  }
</script>

<h1>お知らせ</h1>
{#if error}<p role="alert">{error}</p>{/if}
{#each rows.items as row (row.id)}<article>
    <h2>{row.title}</h2>
    <StatusPill status={row.kind} label={noticeLabel(row.kind)} />
    <p>{timeLabel(row.publish_at)}</p>
    <button on:click={() => edit(row)}>編集</button><button on:click={() => remove(row.id)}
      >削除</button
    >
  </article>{/each}
{#if rows.next_cursor}<a href={'/admin/notices?cursor=' + encodeURIComponent(rows.next_cursor)}
    >次のページ</a
  >{/if}
<form on:submit|preventDefault={save}>
  <h2>{id ? '編集' : '作成・予約公開'}</h2>
  <label
    >種類<select bind:value={kind}
      >{#each noticeKinds as value (value)}
        <option {value}>{noticeLabel(value)}</option>{/each}</select
    ></label
  >
  {#if !id}
    <label>
      <input type="checkbox" bind:checked={sendEmail} disabled={!canSendNotice(kind)} />
      メールでも送る
    </label>
    {#if sendEmail && canSendNotice(kind)}
      <p>
        {kind === 'important'
          ? '全利用者へ重要通知を送ります。'
          : '宣伝メールを許可している利用者へ送ります。'}
      </p>
    {/if}
  {/if}
  <label>タイトル<input bind:value={title} required /></label><label
    >本文<textarea bind:value={body} required></textarea></label
  >
  <label>対象アプリID<input bind:value={appId} /></label>
  <label><input type="checkbox" bind:group={platforms} value="android" />Android</label>
  <label><input type="checkbox" bind:group={platforms} value="windows" />Windows</label>
  <label><input type="checkbox" bind:checked={ownersOnly} />保有者のみ</label>
  <label>公開日時（UTC）<input type="datetime-local" bind:value={publishAt} required /></label>
  <button disabled={busy}>保存</button><button type="button" on:click={() => (id = '')}>新規</button
  >
</form>
