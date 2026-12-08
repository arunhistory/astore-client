<script lang="ts">
  import '../style.css';
  import { me, notice } from '$lib/session';
</script>

<header>
  <a href="/">A Store</a>
  <nav aria-label="メイン">
    <a href="/apps">アプリ</a>
    <a href="/library">ライブラリ</a>
    <a href="/notices">お知らせ</a>
    <a href="/help">ヘルプ</a>
    <a href="/account">アカウント</a>
    {#if !$me}<a href="/login">ログイン</a>{/if}
  </nav>
</header>
<main>
  {#if $notice}<p role="status">{$notice}</p>{/if}
  <slot />
</main>
<footer>
  <a href="/contact">お問い合わせ</a>
  <a href="/legal/terms">利用規約</a>
  <a href="/legal/privacy">プライバシー</a>
  <a href="/legal/tokushoho">特商法表記</a>
  <a href="/legal/refund">返金規定</a>
  <a href="/legal/license">ライセンス規約</a>
</footer>
