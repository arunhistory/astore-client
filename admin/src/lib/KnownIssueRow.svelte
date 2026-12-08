<script lang="ts">
  import { keywords } from './settings';
  import type { KnownIssue } from './settings';

  type Input = Omit<KnownIssue, 'id'>;
  export let row: Input;
  export let creating = false;
  export let busy = false;
  export let save: (value: Input) => Promise<void>;
  export let remove: (() => Promise<void>) | undefined = undefined;
  let appId = row.app_id ?? '';
  let words = row.keywords.join('\n');
  let reply = row.reply;
  let active = row.active;

  function submit() {
    return save({ app_id: appId.trim() || null, keywords: keywords(words), reply, active });
  }
</script>

<form on:submit|preventDefault={submit}>
  <h3>{creating ? '既知不具合追加' : row.keywords.join(' / ')}</h3>
  <fieldset disabled={busy}>
    <label>対象アプリID（任意）<input bind:value={appId} /></label>
    <label>キーワード（1行に1件）<textarea bind:value={words} required></textarea></label>
    <label>返信文<textarea bind:value={reply} required rows="4"></textarea></label>
    <label><input type="checkbox" bind:checked={active} />有効</label>
    <button disabled={!keywords(words).length || !reply.trim()}>保存</button>
    {#if remove}
      <button type="button" on:click={remove}>削除</button>
    {/if}
  </fieldset>
</form>
