<script lang="ts">
  import AppIcon from './AppIcon.svelte';
  import { priceLabel } from '../format';
  import type { AppSummary } from '../types';
  export let app: AppSummary;
</script>

<a class="app-card-v" href={'/apps/' + app.slug}>
  <span class="card-icon-mobile"><AppIcon {app} size={92} /></span>
  <span class="card-icon-desktop"><AppIcon {app} size={104} /></span>
  <strong>{app.name}</strong><span>{priceLabel(app.is_free ? null : app.price_from_jpy)}</span>
</a>
