<script lang="ts">
  import type { AdminFaq } from './settings';

  export let row: AdminFaq;
  export let creating = false;
  export let busy = false;
  export let save: (value: AdminFaq) => Promise<void>;
  export let remove: (() => Promise<void>) | undefined = undefined;
  let draft = { ...row };
</script>

<form on:submit|preventDefault={() => save({ ...draft })}>
  <h3>{creating ? 'FAQ追加' : row.title}</h3>
  <fieldset disabled={busy}>
    <label>Slug<input bind:value={draft.slug} required /></label>
    <label>タイトル<input bind:value={draft.title} required /></label>
    <label>本文<textarea bind:value={draft.body_md} required rows="4"></textarea></label>
    <label>対象アプリSlug（任意）<input bind:value={draft.app_slug} /></label>
    <label>
      並び順<input type="number" min="0" step="1" bind:value={draft.sort_order} required />
    </label>
    <button disabled={!draft.slug.trim() || !draft.title.trim() || !draft.body_md.trim()}>
      保存
    </button>
    {#if remove}
      <button type="button" on:click={remove}>削除</button>
    {/if}
  </fieldset>
</form>
