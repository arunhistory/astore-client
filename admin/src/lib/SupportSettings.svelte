<script lang="ts">
  import { request, errorMessage } from './session';
  import type { Faq, Page } from './types';
  type AdminFaq = Faq & { sort_order: number };
  type KnownIssue = {
    id: string;
    app_id: string | null;
    keywords: string[];
    reply: string;
    active: boolean;
  };
  let faqs: AdminFaq[] = [];
  let known: KnownIssue[] = [];
  let rules = '';
  let faqText = '';
  let issueText = '';
  let faqId = '';
  let issueId = '';
  let error = '';
  let message = '';
  let busy = false;
  let faqCursor: string | null = null;
  let issueCursor: string | null = null;
  async function run(fn: () => Promise<void>) {
    if (busy) return;
    busy = true;
    error = '';
    try {
      await fn();
      message = '取得・保存しました';
    } catch (e) {
      error = errorMessage(e);
    } finally {
      busy = false;
    }
  }
  async function getFaq(cursor = '') {
    const value = await request<Page<AdminFaq>>(
      '/admin/v1/faqs?' + new URLSearchParams(cursor ? { cursor } : {}),
    );
    faqs = value.items;
    faqCursor = value.next_cursor;
  }
  async function getIssues(cursor = '') {
    const value = await request<Page<KnownIssue>>(
      '/admin/v1/known-issues?' + new URLSearchParams(cursor ? { cursor } : {}),
    );
    known = value.items;
    issueCursor = value.next_cursor;
  }
  function editFaq(row: AdminFaq) {
    faqId = row.slug;
    faqText = JSON.stringify(row, null, 2);
  }
  function editIssue(row: KnownIssue) {
    issueId = row.id;
    const { app_id, keywords, reply, active } = row;
    issueText = JSON.stringify({ app_id, keywords, reply, active }, null, 2);
  }
  function newFaq() {
    faqId = '';
    faqText = JSON.stringify(
      { slug: '', title: '', body_md: '', app_slug: null, sort_order: 0 },
      null,
      2,
    );
  }
  function newIssue() {
    issueId = '';
    issueText = JSON.stringify({ app_id: null, keywords: [], reply: '', active: true }, null, 2);
  }
</script>

<section>
  <h2>FAQ管理</h2>
  {#if error}<p role="alert">{error}</p>{/if}
  {#if message}<p role="status">{message}</p>{/if}
  <button disabled={busy} on:click={() => run(() => getFaq())}>FAQ一覧取得</button>
  <button on:click={newFaq}>FAQ新規</button>
  {#each faqs as row}<article>
      <h3>{row.title}</h3>
      <button on:click={() => editFaq(row)}>編集</button>
      <button
        disabled={busy}
        on:click={() =>
          run(async () => {
            if (confirm('FAQを削除しますか？')) {
              await request('/admin/v1/faqs/' + encodeURIComponent(row.slug), 'DELETE');
              await getFaq();
            }
          })}>削除</button
      >
    </article>{/each}
  {#if faqCursor}<button on:click={() => run(() => getFaq(faqCursor ?? ''))}>次のFAQ</button>{/if}
  <label>FAQ入力（JSON）<textarea bind:value={faqText} rows="8"></textarea></label>
  <button
    disabled={busy || !faqText}
    on:click={() =>
      run(async () => {
        await request(
          '/admin/v1/faqs' + (faqId ? '/' + encodeURIComponent(faqId) : ''),
          faqId ? 'PATCH' : 'POST',
          JSON.parse(faqText),
        );
        await getFaq();
      })}>FAQ保存</button
  >
</section>
<section>
  <h2>既知の不具合</h2>
  <button disabled={busy} on:click={() => run(() => getIssues())}>既知不具合一覧取得</button>
  <button on:click={newIssue}>既知不具合新規</button>
  {#each known as row}<article>
      <p>{row.keywords.join(' / ')} / {row.active ? '有効' : '無効'}</p>
      <button on:click={() => editIssue(row)}>編集</button>
      <button
        disabled={busy}
        on:click={() =>
          run(async () => {
            if (confirm('既知不具合を削除しますか？')) {
              await request('/admin/v1/known-issues/' + row.id, 'DELETE');
              await getIssues();
            }
          })}>削除</button
      >
    </article>{/each}
  {#if issueCursor}<button on:click={() => run(() => getIssues(issueCursor ?? ''))}
      >次の既知不具合</button
    >{/if}
  <label>既知不具合入力（JSON）<textarea bind:value={issueText} rows="8"></textarea></label>
  <button
    disabled={busy || !issueText}
    on:click={() =>
      run(async () => {
        await request(
          '/admin/v1/known-issues' + (issueId ? '/' + issueId : ''),
          issueId ? 'PATCH' : 'POST',
          JSON.parse(issueText),
        );
        await getIssues();
      })}>既知不具合保存</button
  >
</section>
<section>
  <h2>自動分類ルール</h2>
  <button
    disabled={busy}
    on:click={() =>
      run(async () => {
        rules = JSON.stringify(await request('/admin/v1/support-rules'), null, 2);
      })}>分類ルール取得</button
  >
  <label>分類ルール（JSON）<textarea bind:value={rules} rows="12"></textarea></label>
  <button
    disabled={busy || !rules}
    on:click={() =>
      run(async () => {
        if (confirm('分類ルールを全件置き換えますか？'))
          await request('/admin/v1/support-rules', 'PUT', JSON.parse(rules));
      })}>全件保存</button
  >
</section>
