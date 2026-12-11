import adapter from '@sveltejs/adapter-static';
export default {
  kit: {
    // SvelteKit の起動用インラインスクリプトだけをハッシュで許可する（nginx の CSP と二重に効く）。
    csp: { mode: 'hash', directives: { 'script-src': ['self'] } },
    paths: { base: '/admin' },
    adapter: adapter({ fallback: 'index.html' }),
  },
};
