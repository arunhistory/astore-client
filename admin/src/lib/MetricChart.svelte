<script lang="ts">
  import uPlot from 'uplot';
  import 'uplot/dist/uPlot.min.css';
  import { onMount } from 'svelte';

  export let label: string;
  export let points: [number[], number[]];
  let root: HTMLDivElement;

  onMount(() => {
    const chart = new uPlot(
      {
        title: label,
        width: Math.max(250, root.clientWidth),
        height: 200,
        series: [{}, { label, stroke: '#164d91' }],
      },
      points,
      root,
    );
    const observer = new ResizeObserver(() => {
      chart.setSize({ width: Math.max(250, root.clientWidth), height: 200 });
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
    <p>{new Date(x * 1000).toLocaleString()}：{points[1][i]}</p>
  {/each}
</details>
