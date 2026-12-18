<script lang="ts">
  export let name: string;
  export let size = 24;
  const paths: Record<string, string> = {
    apps: 'M4 20V10H8V20Z M10 20V4H14V20Z M16 20V13H20V20Z',
    home: 'M3 10 12 3l9 7v10h-7v-6h-4v6H3Z',
    search: 'M21 21l-6-6 M17 10a7 7 0 1 1-14 0 7 7 0 0 1 14 0Z',
    library: 'M4 4h4v16H4z M10 4h4v16h-4z M16 5l4-1 4 15-4 1z',
    account: 'M20 21v-2a8 8 0 0 0-16 0v2 M16 8a4 4 0 1 1-8 0 4 4 0 0 1 8 0Z',
    bell: 'M18 8a6 6 0 0 0-12 0c0 8-3 8-3 9h18c0-1-3-1-3-9 M10 21h4',
    back: 'M19 12H5 M12 5l-7 7 7 7',
    share: 'M12 16V3 M8 7l4-4 4 4 M5 12v9h14v-9',
    chevron: 'm9 5 7 7-7 7',
    info: 'M12 11v6 M12 7h.01 M22 12a10 10 0 1 1-20 0 10 10 0 0 1 20 0Z',
    download: 'M12 3v12 M7 10l5 5 5-5 M4 16v5h16v-5',
    android: 'M5 16v-5a7 7 0 0 1 14 0v5Z M7 5 5 2 M17 5l2-3 M9 10h.01 M15 10h.01',
    windows: 'M3 5l8-1v7H3z M13 4l8-1v8h-8z M3 13h8v7l-8-1z M13 13h8v8l-8-1z',
  };
</script>

<svg
  width={size}
  height={size}
  viewBox="0 0 24 24"
  fill="none"
  stroke="currentColor"
  stroke-width="2"
  stroke-linecap="round"
  stroke-linejoin="round"
  aria-hidden="true"
>
  <path d={paths[name] ?? paths.info} />
</svg>
