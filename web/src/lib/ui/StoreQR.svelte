<script lang="ts">
  import { onMount } from 'svelte';
  import QRCode from 'qrcode';

  export let compact = false;
  $: size = compact ? 96 : 160;

  let image = '';
  let error = false;
  onMount(async () => {
    try {
      image = await QRCode.toDataURL(new URL('/get-app', location.origin).href, {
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
    {compact ? 'A Store アプリから入手できます' : 'Android 版は A Store アプリから入手できます'}
  </p>
  {#if image}<img
      src={image}
      alt="A Store アプリ入手用 QR コード"
      width={size}
      height={size}
    />{/if}
  {#if error}<p>QRコードを表示できませんでした。</p>{/if}
  <p><a href="/get-app">{compact ? '入手方法' : 'Android アプリの入手方法'}</a></p>
</div>
