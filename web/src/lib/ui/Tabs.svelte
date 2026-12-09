<script lang="ts">
  export let items: { id: string; label: string }[];
  export let selected: string;
  export let change: (id: string) => void;
</script>

<div class="tabs" role="group" aria-label="表示切替">
  {#each items as item (item.id)}
    <button
      type="button"
      class:active={selected === item.id}
      aria-pressed={selected === item.id}
      on:click={() => change(item.id)}>{item.label}</button
    >
  {/each}
</div>
