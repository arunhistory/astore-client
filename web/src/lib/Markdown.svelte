<script lang="ts">
  import { marked } from 'marked';
  import DOMPurify from 'dompurify';

  export let body = '';

  function renderMarkdown(node: HTMLDivElement, value: string) {
    function update(text: string) {
      const fragment = DOMPurify.sanitize(marked.parse(text, { async: false }) as string, {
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
        RETURN_DOM_FRAGMENT: true,
      });
      node.replaceChildren(fragment);
    }
    update(value);
    return { update };
  }
</script>

<div class="markdown" use:renderMarkdown={body}></div>
