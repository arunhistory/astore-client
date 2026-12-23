<script lang="ts">
  import { onMount } from 'svelte';
  import { request, errorMessage } from './session';
  import { segment } from './api';
  import { walletAdjustValid, type Wallet } from './payments-admin';
  import type { AdminApp } from './types';
  export let userId: string;
  let wallets: Wallet[] = [];
  let apps: AdminApp[] = [];
  let appId = '';
  let currency = '';
  let delta = 0;
  let reason = '';
  let busy = false;
  let error = '';
  let message = '';
  $: current = wallets.find((w) => w.app_id === appId && w.currency === currency)?.balance ?? 0;
  async function load() {
    const [w, a] = await Promise.all([
      request<{ items: Wallet[] }>('/admin/v1/users/' + segment(userId) + '/wallets'),
      request<{ items: AdminApp[] }>('/admin/v1/apps'),
    ]);
    wallets = w.items;
    apps = a.items.filter((x) => !x.is_store);
  }
  onMount(() => {
    load().catch((e) => (error = errorMessage(e)));
  });
  function pick(w: Wallet) {
    appId = w.app_id;
    currency = w.currency;
  }
  async function save() {
    if (
      busy ||
      !appId ||
      !/^[a-z][a-z0-9_]{1,30}$/.test(currency) ||
      !walletAdjustValid(delta, reason, current)
    )
      return;
    busy = true;
    error = '';
    message = '';
    try {
      const result = await request<{ balance: number }>(
        '/admin/v1/users/' + segment(userId) + '/wallets',
        'POST',
        {
          app_id: appId,
          currency,
          delta,
          reason: reason.trim(),
        },
      );
      message = '残りは ' + result.balance + ' になりました';
      delta = 0;
      reason = '';
      await load();
    } catch (e) {
      error = errorMessage(e);
    } finally {
      busy = false;
    }
  }
</script>

<section>
  <h2>ウォレット（コインなど）</h2>
  {#if error}<p role="alert">{error}</p>{/if}
  {#if message}<p role="status">{message}</p>{/if}
  {#if wallets.length === 0}<p>ウォレットはありません。</p>{/if}
  <ul>
    {#each wallets as w (w.app_id + w.currency)}
      <li>
        {w.app_name}・{w.currency}：{w.balance}{w.debt ? '（未回収 ' + w.debt + '）' : ''}
        <button type="button" on:click={() => pick(w)}>これを直す</button>
      </li>
    {/each}
  </ul>
  <form on:submit|preventDefault={save}>
    <label
      >製品
      <select bind:value={appId}>
        <option value="">選んでください</option>
        {#each apps as a (a.id)}<option value={a.id}>{a.name}</option>{/each}
      </select>
    </label>
    <label>通貨（英小文字）<input bind:value={currency} maxlength="31" /></label>
    <label>足す数（引くときはマイナス）<input type="number" bind:value={delta} /></label>
    <label>理由（必須。監査に残ります）<input bind:value={reason} maxlength="500" /></label>
    <p>今の残り：{current}。TOTP の確認があります。</p>
    <button disabled={busy || !appId || !walletAdjustValid(delta, reason, current)}>保存</button>
  </form>
</section>

<style>
  label {
    display: block;
    margin: 8px 0;
  }
</style>
