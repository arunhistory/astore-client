<script lang="ts">
  import ActionBar from './ui/ActionBar.svelte';
  import RolloutBar from './ui/RolloutBar.svelte';
  import StatusPill from './ui/StatusPill.svelte';
  import Chip from './ui/Chip.svelte';
  import ChipRow from './ui/ChipRow.svelte';
  import { osLabel, timeLabel, sizeLabel } from './format';
  import { label, playProtectWarningLabel } from './labels';
  import { actionNames, releaseActions, rolloutLabel } from './model';
  import type { AdminRelease, ReleaseAction, Platform, RollbackCandidate } from './types';
  export let releases: AdminRelease[] = [];
  export let candidates: Partial<Record<Platform, RollbackCandidate | null>> = {};
  export let busy = false;
  export let execute: (id: string, action: ReleaseAction) => void;
  export let rollback: (platform: Platform) => void;
  export let edit: (id: string, changelog: string) => void;
  let selectedId = releases.find((row) => row.state === 'live')?.id ?? releases[0]?.id ?? '';
  let platform: Platform | '' = '';
  $: filtered = releases.filter((row) => !platform || row.platform === platform);
  let draft: { id: string; source: string; body: string } | null = null;
  $: selected = releases.find((r) => r.id === selectedId);
  $: changelog =
    draft && draft.id === selected?.id && draft.source === selected.changelog
      ? draft.body
      : (selected?.changelog ?? '');
  $: buttons = selected ? releaseActions(selected.actions, selected.state) : [];

  function selectPlatform(value: Platform) {
    platform = value;
    selectedId =
      releases.find((row) => row.platform === value && row.state === 'live')?.id ??
      releases.find((row) => row.platform === value)?.id ??
      '';
  }
</script>

<ChipRow>
  <Chip selected={platform === 'android'} on:click={() => selectPlatform('android')}>Android</Chip>
  <Chip selected={platform === 'windows'} on:click={() => selectPlatform('windows')}>Windows</Chip>
  <Chip selected={!platform} on:click={() => (platform = '')}>すべて</Chip>
</ChipRow>
<section>
  <h2>取込履歴・検査結果</h2>
  <label
    >対象リリース
    <select bind:value={selectedId} disabled={busy}>
      <option value="">選択してください</option>
      {#each filtered as release (release.id)}
        <option value={release.id}>
          {release.version_name} / {osLabel(release.platform)} / {label(release.state)}
        </option>
      {/each}
    </select>
  </label>
  {#if selected}
    <ActionBar count={buttons.length + Number(!!candidates[selected.platform])}>
      {#each buttons as action (action)}
        <button
          class:danger={action === 'halt'}
          disabled={busy}
          on:click={() => selected && execute(selected.id, action)}>{actionNames[action]}</button
        >
      {/each}
      {#if candidates[selected.platform]}
        <button class="ink" disabled={busy} on:click={() => selected && rollback(selected.platform)}
          >戻す</button
        >
      {/if}
    </ActionBar>
    <div class="release-version">{selected.version_name}</div>
    <p>取込元：{selected.github_tag ?? '手動アップロード'}</p>
    <p><StatusPill status={selected.state} label={'状態：' + label(selected.state)} /></p>
    <p>段階：{rolloutLabel(selected.rollout_percent, selected.rollout_next_at).progress}</p>
    <RolloutBar percent={selected.rollout_percent} />
    <p>次回：{selected.rollout_percent === 100 ? '完了' : timeLabel(selected.rollout_next_at)}</p>
    {#if selected.reject_reason}<p>{selected.reject_reason}</p>{/if}
    {#if selected.import_job}
      <p>
        {label(selected.import_job.status)} / {selected.import_job.step ?? ''} /
        {selected.import_job.error ?? ''}
      </p>
    {/if}
    <h3>検査結果</h3>
    {#if selected.target_sdk != null}<p>対象 Android API：{selected.target_sdk}</p>{/if}
    {#each selected.play_protect_warnings ?? [] as warning (warning)}
      <p role="status">{playProtectWarningLabel(warning)}</p>
    {/each}
    {#each selected.files as file (file.id)}
      <p class="release-files">
        {file.filename} / {sizeLabel(file.size_bytes)} / {label(file.status)}
        / {file.sha256}
      </p>
    {/each}
    <label
      >更新履歴<textarea
        value={changelog}
        on:input={(event) => {
          if (selected) {
            draft = {
              id: selected.id,
              source: selected.changelog,
              body: event.currentTarget.value,
            };
          }
        }}
      ></textarea></label
    >
    <button disabled={busy} on:click={() => selected && edit(selected.id, changelog)}>
      更新履歴保存
    </button>
    {#if candidates[selected.platform]}
      <p>
        戻し先：{candidates[selected.platform]?.version_name}
        / {candidates[selected.platform]?.file_present ? '即時' : '再取込'}
      </p>
    {/if}
  {/if}
</section>
<section>
  <h2>履歴</h2>
  <ul class="release-history">
    {#each filtered as release (release.id)}
      <li>
        {release.version_name} · {osLabel(release.platform)}
        <StatusPill status={release.state} />
        {#each release.play_protect_warnings ?? [] as warning (warning)}
          <p>{playProtectWarningLabel(warning)}</p>
        {/each}
      </li>
    {/each}
  </ul>
</section>
