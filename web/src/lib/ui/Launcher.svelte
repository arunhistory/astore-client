<script lang="ts">
  import { displayConfig } from '$lib/driven';
  import { launcherStore } from '$lib/platform';
  import words from '$lib/i18n/ja.json';
  $: url = launcherStore($displayConfig.windows_launcher);
</script>

{#if url}
  <a class="button outline" href={url} rel="external noreferrer">{words['store.get']}</a>
{:else}
  <span>{words['store.preparing']}</span>
{/if}
