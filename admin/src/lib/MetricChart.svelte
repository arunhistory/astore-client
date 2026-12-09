<script lang="ts">
  import uPlot from 'uplot';
  import 'uplot/dist/uPlot.min.css';
  import { timeLabel } from './format';
  import { onMount } from 'svelte';

  export let label: string;
  export let points: [number[], number[]];
  let root: HTMLDivElement;

  onMount(() => {
    const chart = new uPlot(
      {
        title: label,
        width: Math.max(1, root.clientWidth),
        height: 200,
        series: [
          {},
          { label, stroke: getComputedStyle(root).getPropertyValue('--c-primary').trim() },
        ],
      },
      points,
      root,
    );
    const observer = new ResizeObserver(() => {
      chart.setSize({ width: Math.max(1, root.clientWidth), height: 200 });
    });
    observer.observe(root);
    return () => {
      observer.disconnect();
      chart.destroy();
    };
  });
</script>

<div bind:this={root} aria-label={label} role="img"></div>
<details>
  <summary>{label}の数値</summary>
  {#each points[0] as x, i (x)}
    <p>{timeLabel(new Date(x * 1000).toISOString())}：{points[1][i]}</p>
  {/each}
</details>
