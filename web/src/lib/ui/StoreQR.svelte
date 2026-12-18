<script lang="ts">
  import { onMount } from 'svelte';
  import { publicConfig } from '../features';
  import QRCode from 'qrcode';

  export let compact = false;
  export let path = '/get-app';
  $: size = compact ? 96 : 160;

  let image = '';
  let error = false;
  onMount(async () => {
    try {
      image = await QRCode.toDataURL(new URL(path, location.origin).href, {
        width: size,
        margin: 4,
        errorCorrectionLevel: 'M',
      });
    } catch {
      error = true;
    }
  });
</script>

<div class="store-qr">
  <p>
    {compact ? '' : 'Android 版は '}{$publicConfig.store_name} アプリから入手できます
  </p>
  {#if image}<img
      src={image}
      alt="{$publicConfig.store_name} アプリ入手用 QR コード"
      width={size}
      height={size}
    />{/if}
  {#if error}<p>QRコードを表示できませんでした。</p>{/if}
  <p><a href={path}>{compact ? '入手方法' : 'Android アプリの入手方法'}</a></p>
</div>
