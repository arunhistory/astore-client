<script lang="ts">
  import Icon from './Icon.svelte';
  export let kind = 'info';
  export let title = '';
</script>

<div class={'info-banner ' + kind}>
  <Icon name="info" />
  <div>
    {#if title}<strong>{title}</strong>{/if}<slot />
  </div>
</div>
