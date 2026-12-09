<script lang="ts">
  import { osLabel } from '../format';
  import Icon from './Icon.svelte';
  export let platform: string;
</script>
<span class="os-badge"><Icon name={platform} size={16} />{osLabel(platform)}</span>

