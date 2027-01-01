<script lang="ts">
  import { ageLabel } from '$lib/demographics';
  import { label } from '$lib/labels';
  import { timeLabel } from '$lib/format';
  import { request, errorMessage } from '$lib/session';
  import { validReason } from '$lib/model';
  import WalletPanel from '$lib/WalletPanel.svelte';
  import InitialPassword from '$lib/InitialPassword.svelte';
  import type { AdminUser, InitialIssued, InitialState } from '$lib/types';
  import type { PageData } from './$types';
  export let data: PageData;
  let user = data.user;
  let birthDate = '';
  let correctionReason = '';
  let productId = '';
  let grantReason = '';
  let revokeReason = '';
  let suspendReason = '';
  let extendReason = '';
  let unsuspendReason = '';
  let hours = 24;
  let error = '';
  let message = '';
  let busy = false;
  const root = '/admin/v1/users/' + user.id;
  let issued: InitialIssued | null = null;
  const initialLabels: Record<InitialState, string> = {
    not_issued: 'まだ発行していません',
    issued: '発行済み（本人の変更待ち）',
    expired: '期限切れ',
    locked: 'まちがえすぎて使えません',
    done: '本人がパスワードを決めました',
  };
  async function toggleStaff() {
    const next = !user.is_staff;
    if (!confirm(next ? '自社アプリの全機能を使えるようにしますか？' : '運営用を外しますか？'))
      return;
    await run(root + '/staff', { is_staff: next });
  }
  async function issueInitial() {
    if (busy) return;
    if (
      user.initial_password?.state === 'issued' &&
      !confirm('発行し直しますか？ 前の初回パスワードは使えなくなります。')
    )
      return;
    busy = true;
    error = '';
    message = '';
    issued = null;
    try {
      issued = await request<InitialIssued>(root + '/initial-password', 'POST', {});
      user = issued.user;
    } catch (e) {
      error = errorMessage(e);
    } finally {
      busy = false;
    }
  }
  const causes: Record<string, string> = {
    admin: '運営が止めた',
    review: 'レビューの違反が続いた',
    chargeback: 'カード会社への支払い取り消し',
  };
  function suspendCause(reason: string | null | undefined) {
    return reason ? (causes[reason] ?? reason) : '記録なし';
  }
  async function run(path: string, body?: unknown) {
    if (busy) return;
    busy = true;
    error = '';
    try {
      user = await request<AdminUser>(path, 'POST', body);
      message = '更新しました';
    } catch (e) {
      error = errorMessage(e);
    } finally {
      busy = false;
    }
  }
</script>

<h1>アカウント詳細</h1>
<p>{user.display_name} / {user.email} / {label(user.status)}</p>
<p>確認：{user.email_verified ? '済' : '未'} / 連携：{user.identities.join(', ')}</p>
{#if error}<p role="alert">{error}</p>{/if}
{#if message}<p role="status">{message}</p>{/if}
{#if user.initial_password}
  <section>
    <h2>初回パスワード</h2>
    <p>
      {initialLabels[user.initial_password.state]}{user.initial_password.expires_at
        ? '・期限 ' + timeLabel(user.initial_password.expires_at)
        : ''}
    </p>
    {#if user.initial_password.state !== 'done'}
      <button disabled={busy || user.status !== 'active'} on:click={issueInitial}
        >{user.initial_password.state === 'not_issued'
          ? '初回パスワードを発行'
          : '初回パスワードを発行し直す'}</button
      >
    {/if}
    {#if issued}<InitialPassword {issued} email={user.is_staff ? user.email : ''} />{/if}
  </section>
{/if}
{#if user.own_domain || user.is_staff}
  <section>
    <h2>運営用アカウント</h2>
    <p>
      {user.is_staff
        ? 'オン：自社アプリの有料機能・広告の制限が外れます。'
        : 'オフ：ふつうのアカウントです。'}
    </p>
    <p>切り替えは、遅くとも7日（外すときは3日）でアプリに届きます。</p>
    <button disabled={busy} on:click={toggleStaff}
      >{user.is_staff ? '運営用を外す' : '運営用にする'}</button
    >
  </section>
{/if}
<section>
  <h2>登録の状況</h2>
  <p>
    プレイヤーレベル：{user.player_level ?? '—'}（経験値 {user.player_xp ?? 0}）
  </p>
  <p>秘密の質問：{user.secret_question_registered ? '登録あり' : '未登録'}</p>
  <p>本名・請求先：{user.billing_registered ? '登録あり' : '未登録'}</p>
  <p>最後に使った日：{user.last_used_at ? timeLabel(user.last_used_at) : '記録なし'}</p>
  <p>
    長く使われていない知らせ：{user.dormant_delete_on
      ? `送信済み（${user.dormant_notices_sent ?? 0}回目まで）・消す日 ${user.dormant_delete_on}`
      : 'なし'}
  </p>
</section>
<section>
  <h2>家族</h2>
  {#if user.family && (user.family.parents.length || user.family.children.length)}
    {#each user.family.parents as p (p.id)}<p>
        保護者：<a href={'/admin/users/' + p.id}>{p.display_name}</a>
      </p>{/each}
    {#each user.family.children as c (c.id)}<p>
        子ども：<a href={'/admin/users/' + c.id}>{c.display_name}</a>
      </p>{/each}
  {:else}<p>家族のつながりなし</p>{/if}
</section>
<section>
  <h2>点数</h2>
  <p>レビューの点：{user.review_standing ?? '—'} / 通報の信頼点：{user.report_trust ?? '—'}</p>
  {#each user.review_standing_events ?? [] as ev, i (i)}<p>
      レビュー {ev.delta > 0 ? '+' : ''}{ev.delta} / {ev.reason} / {timeLabel(
        ev.created_at ?? ev.at ?? '',
      )}
    </p>{/each}
  {#each user.report_trust_events ?? [] as ev, i (i)}<p>
      通報 {ev.delta > 0 ? '+' : ''}{ev.delta} / {ev.reason} / {timeLabel(
        ev.created_at ?? ev.at ?? '',
      )}
    </p>{/each}
</section>
<section>
  <h2>年代</h2>
  <p>{ageLabel(user.age_band)}</p>
  <label>訂正後の生年月日<input type="date" bind:value={birthDate} /></label>
  <label>訂正理由<input bind:value={correctionReason} /></label>
  <button
    disabled={busy || !birthDate || !validReason(correctionReason)}
    on:click={async () => {
      if (!confirm('生年月日を訂正しますか？')) return;
      const body = { birth_date: birthDate, reason: correctionReason };
      birthDate = '';
      correctionReason = '';
      await run(root + '/birth-date', body);
    }}>生年月日を訂正する</button
  >
</section>
<section>
  <h2>制限・テスター</h2>
  <p>
    ロック：{user.locked_until ? timeLabel(user.locked_until) : 'なし'} / ダウンロード制限：{user.download_suspended_until
      ? timeLabel(user.download_suspended_until)
      : 'なし'}
  </p>
  <button disabled={busy || !user.locked_until} on:click={() => run(root + '/unlock')}
    >ロック解除</button
  >
  <button
    disabled={busy || !user.download_suspended_until}
    on:click={() => run(root + '/download-suspension', { action: 'lift' })}>一時制限解除</button
  >
  <label>延長時間<input type="number" min="1" bind:value={hours} /></label>
  <label>延長理由<input bind:value={extendReason} /></label>
  <button
    disabled={busy || !validReason(extendReason) || !hours || hours < 1}
    on:click={() =>
      run(root + '/download-suspension', { action: 'extend', hours, reason: extendReason })}
    >延長</button
  >
  <button disabled={busy} on:click={() => run(root + '/tester', { is_tester: !user.is_tester })}
    >{user.is_tester ? 'テスター解除' : 'テスター設定'}</button
  >
  <label>停止理由<input bind:value={suspendReason} /></label>
  <button
    disabled={busy || !validReason(suspendReason)}
    on:click={() => run(root + '/suspend', { reason: suspendReason })}>アカウント停止</button
  >
  {#if user.status === 'suspended'}
    <p>
      停止のきっかけ：{suspendCause(user.suspend_reason)}{user.suspend_note
        ? '（' + user.suspend_note + '）'
        : ''}
    </p>
    <label>停止を解く理由<input bind:value={unsuspendReason} /></label>
    <button
      disabled={busy || !validReason(unsuspendReason)}
      on:click={async () => {
        if (!confirm('アカウントの停止を解きますか？')) return;
        const reason = unsuspendReason;
        unsuspendReason = '';
        await run(root + '/unsuspend', { reason });
      }}>停止を解く</button
    >
  {/if}
</section>
<section>
  <h2>権利</h2>
  <label>停止理由<input bind:value={revokeReason} /></label>
  {#each user.entitlements as entitlement (entitlement.id)}<article>
      <p>{entitlement.product.name} / {label(entitlement.status)}</p>
      <button
        disabled={busy || !validReason(revokeReason) || entitlement.status !== 'active'}
        on:click={() =>
          run('/admin/v1/entitlements/' + entitlement.id + '/revoke', { reason: revokeReason })}
        >権利停止</button
      >
    </article>{/each}
  <label
    >付与商品<select bind:value={productId}
      ><option value="">選択</option>{#each data.products as product (product.id)}
        <option value={product.id}>{product.name}</option>{/each}</select
    ></label
  >
  <label>付与理由<input bind:value={grantReason} /></label>
  <button
    disabled={busy || !productId || !validReason(grantReason)}
    on:click={() => run(root + '/entitlements', { product_id: productId, reason: grantReason })}
    >権利付与</button
  >
</section>
<WalletPanel userId={user.id} />
<section>
  <h2>セッション</h2>
  {#each user.sessions as row (row.id)}<p>
      {row.device_label} / {timeLabel(row.last_seen_at)}
    </p>{/each}
  <button disabled={busy} on:click={() => run(root + '/sessions/revoke-all')}
    >全セッション失効</button
  >
</section>
<section>
  <h2>最近のセキュリティイベント</h2>
  {#each user.recent_security_events as row (row.id)}
    <p>{timeLabel(row.at)} / {row.kind} / {row.severity}</p>{/each}
</section>
