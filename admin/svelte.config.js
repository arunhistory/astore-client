import adapter from '@sveltejs/adapter-static';
export default { kit: { paths: { base: '/admin' }, adapter: adapter({ fallback: 'index.html' }) } };
