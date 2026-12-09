<script lang="ts">
  export let href: string | undefined = undefined;
  export let selected = false;
</script>

{#if href}
  <a class="chip" class:selected {href} aria-current={selected ? 'page' : undefined}>
    <slot />
  </a>
{:else}
  <button type="button" class="chip" class:selected aria-pressed={selected} on:click>
    <slot />
  </button>
{/if}
