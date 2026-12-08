<script lang="ts">
  import { marked } from 'marked';
  import DOMPurify from 'dompurify';
  export let body = '';
  $: html = DOMPurify.sanitize(marked.parse(body, { async: false }) as string, {
    ALLOWED_TAGS: [
      'h1',
      'h2',
      'h3',
      'h4',
      'h5',
      'h6',
      'p',
      'ul',
      'ol',
      'li',
      'strong',
      'em',
      'a',
      'br',
    ],
    ALLOWED_ATTR: ['href', 'title'],
  });
</script>

<!-- eslint-disable-next-line svelte/no-at-html-tags -->
<div class="markdown">{@html html}</div>
