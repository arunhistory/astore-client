<script lang="ts">
  export let status: string;
  export let label = status;
</script>
<span class={'status-pill status-' + status}>{label}</span>

