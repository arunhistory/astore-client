<script lang="ts">
  import { publicConfig, mailUnavailable } from '$lib/features';
  import { onMount } from 'svelte';
  import { page } from '$app/stores';
  import { json } from '$lib/api';
  import { request, refreshMe, errorMessage } from '$lib/session';

  let message = '確認中';
  let error = '';
  onMount(async () => {
    if (!$publicConfig.mail_enabled) {
      message = mailUnavailable;
      return;
    }
    try {
      const token = $page.url.searchParams.get('token');
      if (!token) throw Error('確認リンクが無効です');
      await request('/v1/me/email/confirm', json('POST', { token }));
      message = 'メールアドレスの変更が完了しました';
      // 確認券はログイン券ではない。既存セッションだけを更新する。
      // 確定後のセッション取得失敗で、確定自体が失敗したとは表示しない。
      await refreshMe().catch(() => undefined);
    } catch (e) {
      error = errorMessage(e);
      message = '';
    }
  });
</script>

<svelte:head><meta name="referrer" content="no-referrer" /></svelte:head>
<section class="auth-card">
  <h1>メールアドレス変更の確認</h1>
  {#if error}<p role="alert">{error}</p>{/if}
  {#if message}<p role="status">{message}</p>{/if}
  {#if message && !error}<p>確認が終わったらアプリに戻ってください。</p>{/if}
  <a href="/login">ログイン</a>
</section>
