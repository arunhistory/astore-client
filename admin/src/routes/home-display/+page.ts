import { get } from 'svelte/store';
import { redirect } from '@sveltejs/kit';
import { session, request } from '$lib/session';
import type { Config, Section, Preview } from '$lib/driven';
import type { PageLoad } from './$types';

export const load: PageLoad = async ({ parent }) => {
  await parent();
  if (!get(session).authenticated) redirect(303, '/admin/login');
  const [sections, config, android, pc] = await Promise.all([
    request<{ items: Section[] }>('/admin/v1/home-sections'),
    request<Config>('/admin/v1/client-config'),
    request<Preview>('/admin/v1/home-preview?platform=android'),
    request<Preview>('/admin/v1/home-preview?platform=pc'),
  ]);
  return { sections: sections.items, config, android, pc };
};
