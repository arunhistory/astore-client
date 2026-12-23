<script lang="ts">
  import { onMount } from 'svelte';
  import { request, errorMessage } from '$lib/session';
  export let appId: string;
  type Kind = 'paid_app' | 'iap' | 'consumable';
  type Status = 'draft' | 'active' | 'retired';
  interface Item {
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
  onMount(refresh);
</script>

<section>
  <h2>商品</h2>
  {#if error}<p role="alert">{error}</p>{/if}
  {#each items as item (item.id)}
    <p>
      {item.name}／¥{item.price_jpy}／{item.status}
      <button type="button" on:click={() => (form = structuredClone(item))}>編集</button>
    </p>
  {/each}
  <button type="button" on:click={() => (form = empty())}>商品を作る</button>
  <form on:submit|preventDefault={save}>
    <label>SKU<input required bind:value={form.sku} disabled={!!form.id} /></label>
    <label
      >種類<select bind:value={form.kind} disabled={!!form.id}>
        <option value="paid_app">買い切りアプリ</option>
        <option value="iap">アプリ内課金</option>
        <option value="consumable">消費型</option>
      </select></label
    >
    <label>商品名<input required bind:value={form.name} /></label>
    <label
      >価格（税込）<input
        required
        type="number"
        min="1"
        max="9999999"
        bind:value={form.price_jpy}
      /></label
    >
    {#each ['android', 'windows'] as os (os)}
      <label
        ><input
          type="checkbox"
          checked={form.platforms.includes(os)}
          on:change={(e) => platform(os, e.currentTarget.checked)}
        />{os}</label
      >
    {/each}
    {#if form.kind === 'consumable'}
      <label>通貨名<input required bind:value={form.grant_currency} /></label>
      <label>数量<input required type="number" min="1" bind:value={form.grant_amount} /></label>
    {/if}
    <label>説明<textarea maxlength="400" bind:value={form.description}></textarea></label>
    <label>並び順<input type="number" bind:value={form.sort} /></label>
    <label><input type="checkbox" bind:checked={form.allow_bank_transfer} />銀行振込を許す</label>
    {#if form.id}
      <label
        >状態<select bind:value={form.status}>
          <option value="draft">下書き</option><option value="active">公開</option><option
            value="retired">終了</option
          >
        </select></label
      >
    {:else}<p>新規商品は下書きで保存されます。</p>{/if}
    <button disabled={busy}>保存（TOTP確認）</button>
  </form>
</section>
