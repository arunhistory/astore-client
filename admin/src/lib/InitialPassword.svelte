<script lang="ts">
  import { timeLabel } from '$lib/format';
  import type { InitialIssued } from '$lib/types';
  export let issued: InitialIssued;
  export let email = '';
  let copied = '';
  $: message = [
    'PenACE.oc のログイン情報です。',
    ...(email ? ['メール：' + email] : []),
    '初回パスワード：' + issued.initial_password,
    '期限：' + timeLabel(issued.expires_at),
    'アプリか ' + location.origin + '/login でログインし、自分のパスワードを決めてください。',
  ].join('\n');
  async function copy(value: string, done: string) {
    try {
      await navigator.clipboard.writeText(value);
      copied = done;
    } catch {
      copied = 'コピーできませんでした。長押しで選んでください';
    }
  }
</script>

<div class="issued" role="status">
  <p>
    <strong>{issued.user.display_name}</strong> の初回パスワード（この画面にしか出ません）
  </p>
  <p><code class="initial-password">{issued.initial_password}</code></p>
  <p>期限：{timeLabel(issued.expires_at)}。5回まちがえると使えなくなります。</p>
  <button type="button" on:click={() => copy(issued.initial_password, 'パスワードをコピーしました')}
    >パスワードをコピー</button
  >
  <button type="button" on:click={() => copy(message, '渡す文をコピーしました')}
    >渡す文をコピー</button
  >
  {#if copied}<p>{copied}</p>{/if}
</div>

<style>
  .issued {
    display: block;
    margin-top: 16px;
    padding: 16px;
    border: 2px solid var(--c-line-strong);
    border-radius: 12px;
  }
  .issued button {
    margin: 0 8px 8px 0;
  }
  .initial-password {
    font-size: 1.4rem;
    letter-spacing: 0.05em;
    user-select: all;
    overflow-wrap: anywhere;
  }
</style>
