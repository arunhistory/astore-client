<script lang="ts">
  export let percent: number;
  const steps = [5, 20, 100];
</script>

<div
  class="rollout-bar"
  role="progressbar"
  aria-label="段階公開"
  aria-valuemin={0}
  aria-valuemax={100}
  aria-valuenow={percent}
>
  {#each steps as step (step)}
    <div><span class:complete={percent >= step}></span><small>{step}%</small></div>
  {/each}
</div>

<style>
  .rollout-bar {
    display: grid;
    grid-template-columns: repeat(3, minmax(0, 1fr));
    gap: 4px;
    margin: 12px 0;
  }
  .rollout-bar > div {
    display: grid;
    gap: 4px;
    text-align: center;
  }
  .rollout-bar span {
    height: 12px;
    border-radius: 4px;
    background: var(--c-primary-soft);
  }
  .rollout-bar span.complete {
    background: var(--c-primary);
  }
</style>
