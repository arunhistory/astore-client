<script lang="ts">
  import { page } from '$app/stores';
  import Button from '$lib/ui/Button.svelte';
  import Icon from '$lib/ui/Icon.svelte';
  $: missing = $page.status === 404;
  $: heading = missing ? 'ページが見つかりません' : '問題が発生しました';
</script>

<svelte:head><title>{heading} | 管理コンソール</title></svelte:head>

<section class="surface-card error-card" aria-labelledby="error-heading">
  <div class="error-icon"><Icon name="info" /></div>
  <p class="status-code">{missing ? 404 : 500}</p>
  <h1 id="error-heading">{heading}</h1>
  {#if missing}
    <p>お探しのページは移動または削除された可能性があります。</p>
    <Button size="lg" href="/admin/">ホームへ戻る</Button>
  {:else}
    <p>時間をおいて、もう一度お試しください。</p>
    <Button size="lg" on:click={() => location.reload()}>再読み込み</Button>
  {/if}
</section>

<style>
  .error-card {
    max-width: 480px;
    margin: 32px auto;
    padding: 32px 24px;
    text-align: center;
    background: var(--c-surface);
    border-radius: 18px;
  }
  .error-icon {
    width: 48px;
    height: 48px;
    margin: 0 auto;
    display: grid;
    place-items: center;
    background: var(--c-primary-soft);
    color: var(--c-primary-strong);
    border-radius: 50%;
  }
  .status-code {
    color: var(--c-muted);
    font-size: 14px;
    margin: 12px 0 4px;
  }
  h1 {
    color: var(--c-ink);
    font-size: 24px;
    margin: 0 0 12px;
  }
  p {
    color: var(--c-ink-2);
    margin: 0 0 20px;
  }
</style>
