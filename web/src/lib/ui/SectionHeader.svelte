<script lang="ts">
  export let title: string;
  export let href: string | undefined = undefined;
</script>

<div class="section-heading">
  <h2>{title}</h2>
  {#if href}<a class="text-link" {href}>すべて</a>{/if}
</div>
