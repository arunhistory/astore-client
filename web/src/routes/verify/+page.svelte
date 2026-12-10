<script lang="ts">
  import { publicConfig, mailUnavailable } from '$lib/features';
  import { onMount } from 'svelte';
  import { page } from '$app/stores';
  import { json } from '$lib/api';
  import { me, request, errorMessage } from '$lib/session';
  import type { Me } from '$lib/types';
  let message = '確認中';
  let error = '';
  onMount(async () => {
    if (!$publicConfig.mail_enabled) {
      message = mailUnavailable;
      return;
    }
    try {
      me.set(
        await request<Me>(
          '/v1/auth/verify-email',
          json('POST', { token: $page.url.searchParams.get('token') }),
        ),
      );
      message = 'メール確認が完了しました';
    } catch (e) {
      error = errorMessage(e);
      message = '';
    }
  });
</script>

<h1>メール確認</h1>
{#if error}<p role="alert">{error}</p>{/if}
<p role="status">{message}</p>
<a href="/apps">アプリを探す</a>
