<script lang="ts">
  export let count = 0;
</script>
{#if count > 0}<div class="action-bar" role="group" aria-label="リリース操作"><slot /></div>{/if}

