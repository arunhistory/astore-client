<script lang="ts">
  import { keywords } from './settings';
  import type { KnownIssue } from './settings';

  type Input = Omit<KnownIssue, 'id'>;
  export let row: Input;
  export let creating = false;
  export let busy = false;
  export let save: (value: Input) => Promise<Input | null>;
  export let remove: (() => Promise<void>) | undefined = undefined;

  let appId = row.app_id ?? '';
  let words = row.keywords.join('\n');
  let reply = row.reply;
  let active = row.active;
  let dirty = false;
  let saving = false;

  function reset(next: Input) {
    appId = next.app_id ?? '';
    words = next.keywords.join('\n');
    reply = next.reply;
    active = next.active;
  }

  function sync(next: Input) {
    if (!dirty && !saving) reset(next);
  }

  $: sync(row);

  async function submit() {
    if (busy || saving) return;
    saving = true;
    try {
      const saved = await save({
        app_id: appId.trim() || null,
        keywords: keywords(words),
        reply,
        active,
      });
      if (saved !== null) {
        reset(saved);
        dirty = false;
      }
    } finally {
      saving = false;
    }
  }
</script>

<form on:submit|preventDefault={submit} on:input={() => (dirty = true)}>
  <h3>{creating ? '既知不具合追加' : row.keywords.join(' / ')}</h3>
  <fieldset disabled={saving}>
    <label>対象アプリID（任意）<input bind:value={appId} /></label>
    <label>キーワード（1行に1件）<textarea bind:value={words} required></textarea></label>
    <label>返信文<textarea bind:value={reply} required rows="4"></textarea></label>
    <label><input type="checkbox" bind:checked={active} />有効</label>
    <button disabled={busy || saving || !keywords(words).length || !reply.trim()}>保存</button>
    {#if remove}
      <button type="button" disabled={busy || saving} on:click={remove}>削除</button>
    {/if}
  </fieldset>
</form>
