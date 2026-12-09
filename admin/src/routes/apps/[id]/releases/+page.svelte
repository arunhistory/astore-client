<script lang="ts">
  import ReleaseManager from './ReleaseManager.svelte';
  import type { PageData } from './$types';
  export let data: PageData;
</script>

{#key data.id}
  <ReleaseManager {data} />
{/key}
