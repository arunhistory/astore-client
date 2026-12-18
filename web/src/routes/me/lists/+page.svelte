<script lang="ts">
  import { me } from '$lib/session';
  import ProductLists from '$lib/ui/ProductLists.svelte';
  import t from '$lib/i18n/ja.json';
</script>

<h1>{t['list.title']}</h1>
{#key $me?.id}<ProductLists />{/key}
