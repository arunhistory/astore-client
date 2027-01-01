<script lang="ts">
  import { onMount } from 'svelte';
  import { request, errorMessage } from '$lib/session';
  import { periodLabels, planProblems, type PlanFields } from '$lib/subscriptions-admin';
  export let appId: string;
  type Kind = 'paid_app' | 'iap' | 'consumable' | 'subscription';
  type Status = 'draft' | 'active' | 'retired';
  interface Item extends PlanFields {
    id?: string;
    app_id: string;
    sku: string;
    kind: Kind;
    name: string;
    platforms: string[];
    price_jpy: number;
    grant_currency: string | null;
    grant_amount: number | null;
    description: string;
    sort: number;
    allow_bank_transfer: boolean;
    status: Status;
  }
  let items: Item[] = [];
  let apps: { id: string; name: string }[] = [];
  const empty = (): Item => ({
    app_id: appId,
    sku: '',
    kind: 'paid_app',
    name: '',
    platforms: ['android'],
    price_jpy: 100,
    grant_currency: null,
    grant_amount: null,
    description: '',
    sort: 0,
    allow_bank_transfer: false,
    status: 'draft',
    period: null,
    trial_days: 0,
    plan_group: null,
    features: [],
  });
  let form = empty();
  let busy = false;
  let error = '';
  async function refresh() {
    try {
      items = (
        await request<{ items: Item[] }>(
          '/admin/v1/products/paid?app_id=' + encodeURIComponent(appId),
        )
      ).items;
    } catch (e) {
      error = errorMessage(e);
    }
  }
  async function save() {
    if (busy) return;
    busy = true;
    error = '';
    try {
      const { id, ...body } = form;
      if (body.kind !== 'consumable') {
        body.grant_currency = null;
        body.grant_amount = null;
      }
      if (body.kind === 'subscription') {
        body.platforms = ['android'];
        body.allow_bank_transfer = false;
      } else {
        body.period = null;
        body.trial_days = 0;
        body.plan_group = null;
        body.features = [];
      }
      await request(
        id ? '/admin/v1/products/' + id : '/admin/v1/products',
        id ? 'PATCH' : 'POST',
        body,
      );
      form = empty();
      await refresh();
    } catch (e) {
      error = errorMessage(e);
    } finally {
      busy = false;
    }
  }
  function platform(value: string, checked: boolean) {
    form.platforms = checked
      ? [...form.platforms.filter((x) => x !== value), value]
      : form.platforms.filter((x) => x !== value);
  }
  // 種類をサブスクにしたとき、まず自分のアプリの 1 行を出しておく。
  function kindChanged() {
    if (form.kind !== 'subscription') return;
    form.period ??= 'month';
    if (form.features.length === 0) form.features = [{ app_id: appId, feature: 'pro' }];
  }
  $: problems = form.kind === 'subscription' ? planProblems(form) : [];
  onMount(async () => {
    await refresh();
    try {
      apps = (await request<{ items: { id: string; name: string }[] }>('/admin/v1/apps')).items;
    } catch (e) {
      error = errorMessage(e);
    }
  });
</script>

<section>
  <h2>商品</h2>
  {#if error}<p role="alert">{error}</p>{/if}
  {#each items as item (item.id)}
    <p>
      {item.name}／¥{item.price_jpy}{item.period
        ? '（' + periodLabels[item.period] + '）'
        : ''}／{item.status}
      <button type="button" on:click={() => (form = structuredClone(item))}>編集</button>
    </p>
  {/each}
  <button type="button" on:click={() => (form = empty())}>商品を作る</button>
  <form on:submit|preventDefault={save}>
    <label>SKU<input required bind:value={form.sku} disabled={!!form.id} /></label>
    <label
      >種類<select bind:value={form.kind} on:change={kindChanged} disabled={!!form.id}>
        <option value="paid_app">買い切りアプリ</option>
        <option value="iap">アプリ内課金</option>
        <option value="consumable">消費型</option>
        <option value="subscription">サブスク</option>
      </select></label
    >
    <label>商品名<input required bind:value={form.name} /></label>
    <label
      >{form.kind === 'subscription' ? '1 回の価格（税込）' : '価格（税込）'}<input
        required
        type="number"
        min="1"
        max="9999999"
        bind:value={form.price_jpy}
      /></label
    >
    {#if form.kind !== 'subscription'}{#each ['android', 'windows'] as os (os)}
        <label
          ><input
            type="checkbox"
            checked={form.platforms.includes(os)}
            on:change={(e) => platform(os, e.currentTarget.checked)}
          />{os}</label
        >
      {/each}{/if}
    {#if form.kind === 'consumable'}
      <label>通貨名<input required bind:value={form.grant_currency} /></label>
      <label>数量<input required type="number" min="1" bind:value={form.grant_amount} /></label>
    {/if}
    {#if form.kind === 'subscription'}
      <label
        >期間<select bind:value={form.period} disabled={!!form.id}>
          <option value="month">月額</option><option value="year">年額</option>
        </select></label
      >
      <label>プランの組<input required bind:value={form.plan_group} disabled={!!form.id} /></label>
      <p>月額と年額のように、どちらか 1 つだけ契約できるものは同じ名前にします。</p>
      <label
        >無料のお試し（日）<input
          required
          type="number"
          min="0"
          max="60"
          bind:value={form.trial_days}
        /></label
      >
      <fieldset>
        <legend>開く機能（アプリと機能の名前）</legend>
        {#each form.features as row, i (i)}
          <div class="feature">
            <select bind:value={row.app_id} aria-label={'アプリ ' + (i + 1)}>
              {#each apps as app (app.id)}<option value={app.id}>{app.name}</option>{/each}
            </select>
            <input bind:value={row.feature} aria-label={'機能 ' + (i + 1)} />
            <button
              type="button"
              on:click={() => (form.features = form.features.filter((_, n) => n !== i))}
              >消す</button
            >
          </div>
        {/each}
        <button
          type="button"
          on:click={() => (form.features = [...form.features, { app_id: appId, feature: '' }])}
          >機能を足す</button
        >
        <p>契約中の人がいる間は、機能を足せますが、減らせません。</p>
      </fieldset>
      <p>値段を変えても、今の契約者は契約したときの値段のままです。</p>
      {#each problems as p (p)}<p role="alert">{p}</p>{/each}
    {/if}
    <label>説明<textarea maxlength="400" bind:value={form.description}></textarea></label>
    <label>並び順<input type="number" bind:value={form.sort} /></label>
    {#if form.kind !== 'subscription'}
      <label><input type="checkbox" bind:checked={form.allow_bank_transfer} />銀行振込を許す</label>
    {/if}
    {#if form.id}
      <label
        >状態<select bind:value={form.status}>
          <option value="draft">下書き</option><option value="active">公開</option><option
            value="retired">終了</option
          >
        </select></label
      >
    {:else}<p>新規商品は下書きで保存されます。</p>{/if}
    <button disabled={busy || problems.length > 0}>保存（TOTP確認）</button>
  </form>
</section>

<style>
  .feature {
    display: flex;
    flex-wrap: wrap;
    gap: 8px;
    margin: 8px 0;
  }
</style>
