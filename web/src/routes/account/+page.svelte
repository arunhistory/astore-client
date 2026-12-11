<script lang="ts">
  import { publicConfig, mailUnavailable } from '$lib/features';
  import { dateLabel, timeLabel } from '$lib/format';
  import Icon from '$lib/ui/Icon.svelte';
  import { goto } from '$app/navigation';
  import { page } from '$app/stores';
  import { navigateAuth } from '$lib/navigation';
  import { json } from '$lib/api';
  import { request, me, refreshMe, errorMessage } from '$lib/session';
  import { validEmail, validName, validPassword } from '$lib/model';
  import Markdown from '$lib/Markdown.svelte';
  import type { Me, SessionItem } from '$lib/types';
  import type { PageData } from './$types';
  export let data: PageData;
  let displayName = data.user.display_name;
  let marketing = data.user.marketing_email;
  let sessions = data.sessions;
  let password = '';
  let newPassword = '';
  let newEmail = '';
  let confirmDelete = false;
  let consents: string[] = [];
  let error = '';
  let message = '';
  let busy = false;
  async function run(action: () => Promise<void>) {
    if (busy) return;
    busy = true;
    error = '';
    message = '';
    try {
      await action();
    } catch (e) {
      error = errorMessage(e);
    } finally {
      busy = false;
    }
  }
  async function reauth() {
    if ($me?.reauth_valid_until && Date.parse($me.reauth_valid_until) > Date.now()) return;
    if (!$me?.has_password) {
      if (!$publicConfig.google_login_enabled) throw Error('Googleログインは現在利用できません');
      await navigateAuth('/v1/auth/google/start?reauth=1&return_to=/account');
      throw Error('Google再認証に移動します');
    }
    const value = password;
    password = '';
    await request('/v1/auth/reauth', json('POST', { password: value }));
    await refreshMe();
  }
  async function update(path: string, body?: unknown) {
    await reauth();
    await request(path, json('POST', body));
    await refreshMe();
    message = '操作を受け付けました';
  }
  async function reloadSessions() {
    sessions = (await request<{ items: SessionItem[] }>('/v1/me/sessions')).items;
  }
</script>

<h1>アカウント設定</h1>
{#if $page.url.searchParams.get('error') === 'reauth_required'}
  <p role="alert">連携の前に再認証してください。</p>
{/if}
{#if error}<p role="alert">{error}</p>{/if}
{#if message}<p role="status">{message}</p>{/if}
{#if $me}
  <section class="profile-heading">
    <span class="account-avatar">{Array.from($me.display_name)[0] ?? 'A'}</span>
    <div>
      <h2>{$me.display_name}</h2>
      <p>{$me.email} / {$me.email_verified ? '確認済み' : '未確認'}</p>
    </div>
  </section>
  {#if !$me.email_verified}
    {#if $publicConfig.mail_enabled}
      <button
        disabled={busy}
        on:click={() =>
          run(async () => {
            const result = await request<{ next_allowed_at: string }>(
              '/v1/auth/resend-verification',
              json('POST'),
            );
            message = '確認メール再送：次回 ' + timeLabel(result.next_allowed_at);
          })}>確認メール再送</button
      >
    {:else}<p role="status">{mailUnavailable}</p>{/if}
  {/if}
  <form
    on:submit|preventDefault={() =>
      run(async () => {
        if (!validName(displayName)) throw Error('表示名を確認してください');
        me.set(
          await request<Me>(
            '/v1/me',
            json('PATCH', { display_name: displayName, marketing_email: marketing }),
          ),
        );
        message = '保存しました';
      })}
  >
    <h2>プロフィール</h2>
    <label>表示名<input bind:value={displayName} /></label>
    <h3>通知</h3>
    <label><input type="checkbox" bind:checked={marketing} />宣伝メールを受け取る</label>
    <button disabled={busy}>保存</button>
  </form>
  <section>
    <h2>端末・セッション</h2>
    {#each sessions as session (session.id)}
      <p>
        {session.device_label} / {timeLabel(session.last_seen_at)}
      </p>
      {#if session.current}<p>現在の端末</p>{/if}
      <button
        disabled={busy}
        on:click={() =>
          run(async () => {
            await request('/v1/me/sessions/' + session.id, json('DELETE'));
            if (session.current) {
              me.set(null);
              await goto('/login');
            } else {
              await reloadSessions();
            }
          })}>ログアウト</button
      >
    {/each}
    <button
      disabled={busy}
      on:click={() =>
        run(async () => {
          await request('/v1/me/sessions/revoke-others', json('POST'));
          await reloadSessions();
        })}>他のすべてからログアウト</button
    >
  </section>
  <section>
    <h2>ログイン方法</h2>
    {#if $me.has_password}<label
        >再認証パスワード<input type="password" bind:value={password} /></label
      >
    {:else if $publicConfig.google_login_enabled}<button
        on:click={() => navigateAuth('/v1/auth/google/start?reauth=1&return_to=/account')}
        >Google再認証</button
      >{/if}
    {#if $publicConfig.mail_enabled}
      {#if $me.pending_email}<p role="status">確認待ち：{$me.pending_email}</p>{/if}
      <label>新メール<input type="email" bind:value={newEmail} /></label>
      <button
        disabled={busy}
        on:click={() =>
          run(async () => {
            if (!validEmail(newEmail)) throw Error('メールを確認してください');
            await update('/v1/me/email', { new_email: newEmail });
          })}>メール変更</button
      >
    {:else}<p>{mailUnavailable}</p>{/if}
    <label>新パスワード<input type="password" bind:value={newPassword} /></label>
    <button
      disabled={busy}
      on:click={() =>
        run(async () => {
          if (!validPassword(newPassword)) throw Error('パスワードは10〜128文字です');
          const value = newPassword;
          newPassword = '';
          await update('/v1/me/password', { new_password: value });
        })}>パスワード変更</button
    >
    <h3>Google連携</h3>
    {#if $me.identities.includes('google')}
      <button
        disabled={busy || !$me.has_password}
        on:click={() =>
          run(async () => {
            await reauth();
            await request('/v1/me/identities/google', json('DELETE'));
            await refreshMe();
          })}>連携解除</button
      >
    {:else if $publicConfig.google_login_enabled}<button
        disabled={busy}
        on:click={() =>
          run(async () => {
            await reauth();
            await navigateAuth('/v1/me/identities/google/link?return_to=/account');
          })}>Google連携追加</button
      >{/if}
  </section>
  <section class="danger-section">
    <h2>アカウント削除</h2>
    {#if $me.status === 'delete_pending'}
      <p role="status">削除予約済み：{dateLabel($me.purge_at)}</p>
      <button
        disabled={busy}
        on:click={() =>
          run(async () => {
            me.set(await request<Me>('/v1/me/delete/cancel', json('POST')));
          })}>削除予約を取り消す</button
      >
    {:else}
      <p>削除予約から30日間は取り消せます。</p>
      <label
        ><input type="checkbox" bind:checked={confirmDelete} />削除予約の内容を確認しました</label
      >
      <button
        class="danger"
        disabled={busy || !confirmDelete}
        on:click={() =>
          run(async () => {
            await reauth();
            const result = await request<{ status: 'delete_pending'; purge_at: string }>(
              '/v1/me/delete',
              json('POST'),
            );
            me.update((user) => (user ? { ...user, ...result } : null));
            confirmDelete = false;
          })}>削除を予約する</button
      >
    {/if}
  </section>
  <section>
    <h2>規約・同意</h2>
    <a class="settings-link" href="/legal/terms">利用規約<Icon name="chevron" /></a>
    <a class="settings-link" href="/legal/privacy">プライバシー<Icon name="chevron" /></a>
  </section>
  {#if $me.consent_required.length}
    <section>
      <h2>規約の再同意</h2>
      {#each data.docs as doc (doc.document_id)}
        <Markdown body={doc.body_md} />
        <label
          ><input
            type="checkbox"
            bind:group={consents}
            value={doc.document_id}
          />{doc.kind}に同意</label
        >
      {/each}
      <button
        disabled={busy || consents.length !== data.docs.length}
        on:click={() =>
          run(async () => {
            me.set(await request<Me>('/v1/me/consents', json('POST', { document_ids: consents })));
          })}>再同意する</button
      >
    </section>
  {/if}
  <button
    disabled={busy}
    on:click={() =>
      run(async () => {
        await request('/v1/auth/logout', json('POST'));
        me.set(null);
        await goto('/');
      })}>ログアウト</button
  >
{/if}
