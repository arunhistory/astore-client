<script lang="ts">
  export let items: { label: string; value: string }[];
</script>

<div class="stats-row">
  {#each items as item (item.label)}
    <div><strong>{item.value}</strong><span>{item.label}</span></div>
  {/each}
</div>
