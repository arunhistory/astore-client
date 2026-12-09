<script lang="ts">
  import { onMount } from 'svelte';
  import QRCode from 'qrcode';

  let image = '';
  let error = false;
  onMount(async () => {
    try {
      image = await QRCode.toDataURL(new URL('/get-app', location.origin).href, {
        width: 160,
        margin: 4,
        errorCorrectionLevel: 'M',
      });
    } catch {
      error = true;
    }
  });
</script>

<div class="store-qr">
  <p>Android 版は A Store アプリから入手できます</p>
  {#if image}<img src={image} alt="A Store アプリ入手用 QR コード" width="160" height="160" />{/if}
  {#if error}<p>QRコードを表示できませんでした。</p>{/if}
  <p><a href="/get-app">Android アプリの入手方法</a></p>
</div>
