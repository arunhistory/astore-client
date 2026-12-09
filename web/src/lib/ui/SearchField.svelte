<script lang="ts">
  import Icon from './Icon.svelte';
  export let value = '';
</script>
<form class="search-field" action="/apps">
  <button type="submit" aria-label="検索"><Icon name="search" /></button>
  <input name="q" aria-label="アプリやゲームを検索" placeholder="アプリやゲームを検索"
    {value} />
</form>

