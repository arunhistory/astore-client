<script lang="ts">
  import { label as valueLabel } from '../labels';
  import { statusColors } from '../status';
  export let status: string;
  export let label = '';
  $: colors = statusColors(status);
</script>

<span
  class="status-pill"
  style:background={'var(' + colors[0] + ')'}
  style:color={'var(' + colors[1] + ')'}>{label || valueLabel(status)}</span
>
