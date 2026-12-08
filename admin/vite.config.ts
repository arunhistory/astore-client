import { sveltekit } from '@sveltejs/kit/vite';
import { defineConfig } from 'vitest/config';
import { readFile } from 'node:fs/promises';
import { createRequire } from 'node:module';
const require = createRequire(import.meta.url);
export default defineConfig(({mode})=>({plugins:[sveltekit(),...(mode==='mock'?[{name:'mock-worker',configureServer(server:any){server.middlewares.use('/admin/mockServiceWorker.js',async (_req:any,res:any,next:any)=>{try{const worker=await readFile(require.resolve('msw/mockServiceWorker.js'));res.setHeader('Content-Type','application/javascript');res.end(worker);}catch(e){next(e);}});}}]:[])],test:{include:['src/**/*.test.ts']}}));