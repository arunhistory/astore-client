<script lang="ts">
  import { sectionPlatforms } from '$lib/wp30';
  import { request, errorMessage } from '$lib/session';
  import { AdminError } from '$lib/api';
  import {
    kinds,
    keys,
    initialParams,
    payload,
    errors,
    type Section,
    type Config,
    type Preview,
  } from '$lib/driven';
  import type { PageData } from './$types';
  export let data: PageData;
  let sections: Section[] = structuredClone(data.sections);
  let config: Config = structuredClone(data.config);
  let android = data.android;
  let pc = data.pc;
  let issues: Record<string, string> = {};
  let error = '';
  let message = '';
  let confirm = '';
  let busy = false;

  function add() {
    if (sections.length >= 30) return;
    sections = [
      ...sections,
      {
        id: '',
        position: sections.length,
        kind: 'featured',
        title: '',
        params: initialParams('featured'),
        platform: 'all',
        enabled: true,
        starts_at: null,
        ends_at: null,
      },
    ];
  }
  function move(index: number, step: number) {
    if (index + step < 0 || index + step >= sections.length) return;
    const next = [...sections];
    [next[index], next[index + step]] = [next[index + step], next[index]];
    sections = next;
  }
  function prepareSections() {
    issues = errors(sections);
    if (!Object.keys(issues).length) confirm = 'sections';
  }
  function dateValue(value: string | null) {
    if (!value) return '';
    const date = new Date(value);
    return new Date(date.getTime() - date.getTimezoneOffset() * 60000).toISOString().slice(0, 16);
  }
  function iso(value: string) {
    return value ? new Date(value).toISOString() : null;
  }
  async function save() {
    if (busy) return;
    busy = true;
    message = '';
    error = '';
    try {
      if (confirm === 'sections') {
        const result = await request<{ items: Section[] }>(
          '/admin/v1/home-sections',
          'PUT',
          payload(sections),
        );
        sections = result.items;
        [android, pc] = await Promise.all([
          request<Preview>('/admin/v1/home-preview?platform=android'),
          request<Preview>('/admin/v1/home-preview?platform=pc'),
        ]);
      } else if (confirm === 'config') {
        const next = {
          ...config,
          texts: Object.fromEntries(Object.entries(config.texts).filter(([, v]) => v !== '')),
        };
        config = await request<Config>('/admin/v1/client-config', 'PUT', next);
      }
      message = '保存しました';
      issues = {};
    } catch (e) {
      error = errorMessage(e);
      if (e instanceof AdminError) issues = e.fields;
    } finally {
      confirm = '';
      busy = false;
    }
  }
</script>

<h1>ホームと表示</h1>
{#if error}<p role="alert">{error}</p>{/if}
{#if message}<p role="status">{message}</p>{/if}
<div class="display-grid">
  <section>
    <h2>ホームの区画</h2>
    {#each sections as section, i (section.id ?? i)}
      <article class="card">
        <h3>区画 {i + 1}</h3>
        <button
          aria-label={'区画 ' + (i + 1) + ' を上へ'}
          disabled={i === 0}
          on:click={() => move(i, -1)}>上へ</button
        >
        <button
          aria-label={'区画 ' + (i + 1) + ' を下へ'}
          disabled={i === sections.length - 1}
          on:click={() => move(i, 1)}>下へ</button
        >
        <button on:click={() => (sections = sections.filter((_, index) => index !== i))}
          >削除</button
        >
        <label
          >種類
          <select
            bind:value={section.kind}
            on:change={() => (section.params = initialParams(section.kind))}
          >
            {#each kinds as kind (kind)}<option value={kind}>{kind}</option>{/each}
          </select>
        </label>
        <label>見出し<input bind:value={section.title} maxlength="40" /></label>
        {#if issues['items.' + i + '.title']}<p class="field-error">
            {issues['items.' + i + '.title']}
          </p>{/if}
        {#if section.kind === 'banner'}
          <label>アプリ slug<input bind:value={section.params.app_slug} /></label>
          <label>説明<input bind:value={section.params.caption} maxlength="60" /></label>
        {:else if section.kind === 'apps'}
          <label
            >アプリ slug（改行区切り）
            <textarea
              value={section.params.slugs?.join('\n') ?? ''}
              on:input={(e) =>
                (section.params.slugs = e.currentTarget.value
                  .split('\n')
                  .map((v) => v.trim())
                  .filter(Boolean))}
            ></textarea>
          </label>
        {:else}
          <label>件数<input type="number" bind:value={section.params.limit} /></label>
          {#if issues['items.' + i + '.params.limit']}<p class="field-error" role="alert">
              {issues['items.' + i + '.params.limit']}
            </p>{/if}
          {#if ['ranking', 'genre'].includes(section.kind)}
            <label
              >ジャンル<select bind:value={section.params.genre}>
                <option value="">指定なし</option>
                {#each ['game', 'tool', 'productivity', 'education', 'entertainment', 'music', 'lifestyle', 'health', 'finance', 'other'] as genre (genre)}<option
                    value={genre}>{genre}</option
                  >{/each}
              </select></label
            >
          {/if}
        {/if}
        {#if issues['items.' + i + '.params']}<p class="field-error">
            {issues['items.' + i + '.params']}
          </p>{/if}
        <label
          >対象<select bind:value={section.platform}>
            {#each sectionPlatforms as p (p.id)}<option value={p.id}>{p.label}</option>{/each}
          </select></label
        >
        <label><input type="checkbox" bind:checked={section.enabled} /> 有効</label>
        <label
          >開始<input
            type="datetime-local"
            value={dateValue(section.starts_at)}
            on:change={(e) => (section.starts_at = iso(e.currentTarget.value))}
          /></label
        >
        <label
          >終了<input
            type="datetime-local"
            value={dateValue(section.ends_at)}
            on:change={(e) => (section.ends_at = iso(e.currentTarget.value))}
          /></label
        >
        {#if issues['items.' + i + '.ends_at']}<p class="field-error">
            {issues['items.' + i + '.ends_at']}
          </p>{/if}
      </article>
    {/each}
    <button on:click={add} disabled={sections.length >= 30}>区画を追加</button>
    <button on:click={prepareSections} disabled={busy}>区画を保存</button>
  </section>
  <aside>
    {#each [{ name: 'Android', value: android }, { name: 'PC', value: pc }] as preview (preview.name)}
      <h2>{preview.name} で見たとき</h2>
      {#each preview.value.sections as section (section.id)}
        <article class="card">
          <strong>{section.title || section.kind}</strong>
          {#if section.hidden}<small>非表示</small>{/if}
          {#each section.items as item, j (j)}<p>{item.name ?? item.title}</p>{/each}
        </article>
      {/each}
    {/each}
  </aside>
</div>
<section>
  <h2>表示設定</h2>
  <label
    ><input
      type="checkbox"
      checked={config.announcement !== null}
      on:change={(e) =>
        (config.announcement = e.currentTarget.checked
          ? { text: '', url: '/', level: 'info' }
          : null)}
    /> お知らせ帯</label
  >
  {#if config.announcement}
    <label>お知らせ文<input bind:value={config.announcement.text} maxlength="120" /></label>
    <label>リンク<input bind:value={config.announcement.url} /></label>
    <label
      >種類<select bind:value={config.announcement.level}
        ><option value="info">案内</option><option value="warn">警告</option></select
      ></label
    >
  {/if}
  <label><input type="checkbox" bind:checked={config.maintenance.enabled} /> メンテナンス</label>
  <label
    >メンテナンス文<textarea bind:value={config.maintenance.message} maxlength="200"
    ></textarea></label
  >
  <label>最低版<input type="number" min="0" bind:value={config.min_store_version_code} /></label>
  {#each keys as key (key)}
    <label
      >{key}<input
        value={config.texts[key] ?? ''}
        maxlength="200"
        on:input={(e) => (config.texts[key] = e.currentTarget.value)}
      /></label
    >
  {/each}
  {#each Object.entries(issues).filter(([key]) => !key.startsWith('items.')) as [key, value] (key)}
    <p class="field-error">{key}: {value}</p>
  {/each}
  <button disabled={busy} on:click={() => (confirm = 'config')}>設定を保存</button>
</section>
{#if confirm}
  <div role="alertdialog" aria-label="保存の確認" class="card">
    <p>60 秒以内に全員に反映されます</p>
    {#if confirm === 'config' && config.maintenance.enabled}<p>
        メンテナンスをオンにしますか？
      </p>{/if}
    <button on:click={save} disabled={busy}>確定</button>
    <button on:click={() => (confirm = '')}>キャンセル</button>
  </div>
{/if}

<style>
  .display-grid {
    display: grid;
    grid-template-columns: 2fr 1fr;
    gap: 16px;
  }
  label {
    display: block;
    margin: 8px 0;
  }
  .field-error {
    color: var(--c-danger, #c62f2f);
  }
  @media (max-width: 700px) {
    .display-grid {
      grid-template-columns: 1fr;
    }
  }
</style>
