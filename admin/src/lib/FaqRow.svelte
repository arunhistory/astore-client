<script lang="ts">
  import type { AdminFaq } from './settings';

  export let row: AdminFaq;
  export let creating = false;
  export let busy = false;
  export let save: (value: AdminFaq) => Promise<AdminFaq | null>;
  export let remove: (() => Promise<void>) | undefined = undefined;

  let draft = { ...row };
  let dirty = false;
  let saving = false;
  $: valid = !!draft.slug.trim() && !!draft.title.trim() && !!draft.body_md.trim();

  function sync(next: AdminFaq) {
    if (!dirty && !saving) draft = { ...next };
  }

  // 一覧取得でサーバー値が変わっても、未保存の入力は上書きしない。
  $: sync(row);

  async function submit() {
    if (busy || saving) return;
    saving = true;
    try {
      const saved = await save({ ...draft });
      if (saved !== null) {
        draft = { ...saved };
        dirty = false;
      }
    } finally {
      saving = false;
    }
  }
</script>

<form on:submit|preventDefault={submit} on:input={() => (dirty = true)}>
  <h3>{creating ? 'FAQ追加' : row.title}</h3>
  <fieldset disabled={saving}>
    <label>Slug<input bind:value={draft.slug} required /></label>
    <label>タイトル<input bind:value={draft.title} required /></label>
    <label>本文<textarea bind:value={draft.body_md} required rows="4"></textarea></label>
    <label>対象アプリSlug（任意）<input bind:value={draft.app_slug} /></label>
    <label>
      並び順<input type="number" min="0" step="1" bind:value={draft.sort_order} required />
    </label>
    <button disabled={busy || saving || !valid}>保存</button>
    {#if remove}
      <button type="button" disabled={busy || saving} on:click={remove}>削除</button>
    {/if}
  </fieldset>
</form>
