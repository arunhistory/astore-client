<script lang="ts">
  export let status: string;
  export let label = '';
</script>

<span class={'status-pill status-' + status}>{label || status}</span>
