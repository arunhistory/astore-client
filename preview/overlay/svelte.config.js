import adapter from '@sveltejs/adapter-static';
export default {
  kit: {
    adapter: adapter({ fallback: 'index.html' }),
    paths: { base: '', relative: true },
    appDir: 'app',
    router: { type: 'hash' },
  },
};
