<script lang="ts">
  import { dateLabel, timeLabel, legalLabel } from '$lib/format';
  import { request, errorMessage } from '$lib/session';
  import type { LegalDoc, LegalKind, Page } from '$lib/types';
  import type { PageData } from './$types';
  export let data: PageData;
  let rows = data.result.items;
  let kind: LegalKind = 'terms';
  let version = '';
  let body = '';
  let requiresConsent = false;
  let publishAt = '';
  let selected = '';
  let consentPage: Page<{ user_id: string; email: string; consented_at: string }> | null = null;
  let error = '';
  let busy = false;
  async function save() {
    busy = true;
    try {
      await request('/admin/v1/legal', 'POST', {
        kind,
        version,
        body_md: body,
        requires_consent: requiresConsent,
        publish_at: new Date(publishAt + 'Z').toISOString(),
      });
      rows = (await request<{ items: (LegalDoc & { consent_count: number })[] }>('/admin/v1/legal'))
        .items;
    } catch (e) {
      error = errorMessage(e);
    } finally {
      busy = false;
    }
  }
  async function consents(id: string, cursor = '') {
    selected = id;
    try {
      consentPage = await request(
        '/admin/v1/legal/' + id + '/consents?' + new URLSearchParams(cursor ? { cursor } : {}),
      );
    } catch (e) {
      error = errorMessage(e);
    }
  }
</script>

<h1>規約管理</h1>
{#if error}<p role="alert">{error}</p>{/if}
{#each rows as row (row.document_id)}<article>
    <h2>{legalLabel(row.kind)} / {row.version}</h2>
    <p>{dateLabel(row.published_at)} / 同意 {row.consent_count}件</p>
    <p>{row.body_md}</p>
    <button on:click={() => consents(row.document_id)}>同意履歴</button>
  </article>{/each}
{#if consentPage}<section>
    <h2>同意履歴</h2>
    {#each consentPage.items as row (row.user_id)}
      <p>{row.email} / {timeLabel(row.consented_at)}</p>{/each}
    {#if consentPage.next_cursor}<button
        on:click={() => consents(selected, consentPage?.next_cursor ?? '')}>次のページ</button
      >{/if}
  </section>{/if}
<form on:submit|preventDefault={save}>
  <h2>規約版登録</h2>
  <label
    >種類<select bind:value={kind}
      >{#each ['terms', 'privacy', 'tokushoho', 'refund', 'license', 'guidelines'] as value (value)}
        <option {value}>{legalLabel(value)}</option>{/each}</select
    ></label
  >
  <label>版<input bind:value={version} required /></label><label
    >本文<textarea bind:value={body} required></textarea></label
  >
  <label><input type="checkbox" bind:checked={requiresConsent} />再同意が必要</label>
  <label>公開日時（UTC）<input type="datetime-local" bind:value={publishAt} required /></label>
  <button disabled={busy}>登録</button>
</form>
