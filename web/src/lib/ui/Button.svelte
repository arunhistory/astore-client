<script lang="ts">
  export let variant = 'primary';
  export let size = 'md';
  export let href: string | undefined = undefined;
  export let disabled = false;
  export let busy = false;
  export let type: 'button' | 'submit' = 'button';
</script>

{#if href && !disabled && !busy}
  <a {href} class={'button ' + variant + ' ' + size}><slot /></a>
{:else}
  <button
    {type}
    disabled={disabled || busy}
    aria-busy={busy}
    class={'button ' + variant + ' ' + size}
    on:click
  >
    {#if busy}<span class="spinner" aria-hidden="true"></span><span class="sr-only">
        処理中
      </span>{:else}<slot />{/if}
  </button>
{/if}
