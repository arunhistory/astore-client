<script lang="ts">
  import { me, request } from './session';
  import { shelfItems } from './profile';
  import AppCardV from './ui/AppCardV.svelte';
  import type { AppSummary } from './types';
  export let title: string;
  export let limit: number;
  let items: AppSummary[] = [];
  let generation = 0;
  async function load(id: string | undefined, count: number, required: boolean | undefined) {
    const current = ++generation;
    items = [];
    if (!id || required) return;
    try {
      const result = await request<{ items: AppSummary[] } | undefined>(
        '/v1/me/age-popular?platform=windows&limit=' + Math.max(3, Math.min(20, count)),
      );
      if (current === generation) items = shelfItems(result);
    } catch {
      if (current === generation) items = [];
    }
  }
  $: void load($me?.id, limit, $me?.profile_required);
</script>

{#if items.length >= 3}
  <section data-kind="age_popular">
    <h2>{title}</h2>
    <div class="card-strip">
      {#each items as app (app.slug)}<AppCardV {app} />{/each}
    </div>
  </section>
{/if}
