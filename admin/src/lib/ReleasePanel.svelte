<script lang="ts">
  import { actionNames, releaseActions, rolloutLabel } from './model';
  import type { AdminRelease, ReleaseAction, Platform, RollbackCandidate } from './types';
  export let releases: AdminRelease[] = [];
  export let candidates: Partial<Record<Platform, RollbackCandidate | null>> = {};
  export let busy = false;
  export let execute: (id: string, action: ReleaseAction) => void;
  export let rollback: (platform: Platform) => void;
  export let edit: (id: string, changelog: string) => void;
  let selectedId = '';
  let draft: { id: string; source: string; body: string } | null = null;
  $: selected = releases.find((r) => r.id === selectedId);
  $: changelog =
    draft && draft.id === selected?.id && draft.source === selected.changelog
      ? draft.body
      : (selected?.changelog ?? '');
  $: buttons = selected ? releaseActions(selected.actions) : [];
</script>

<section>
  <h2>取込履歴・検査結果</h2>
  <label
    >対象リリース<select bind:value={selectedId} disabled={busy}>
      <option value="">選択してください</option>
      {#each releases as release (release.id)}
        <option value={release.id}
          >{release.version_name} / {release.platform} / {release.state}</option
        >
      {/each}
    </select></label
  >
  {#if selected}
    <p>状態：{selected.state}</p>
    <p>段階：{rolloutLabel(selected.rollout_percent, selected.rollout_next_at).progress}</p>
    <p>次回：{rolloutLabel(selected.rollout_percent, selected.rollout_next_at).next}</p>
    {#if selected.reject_reason}<p>{selected.reject_reason}</p>{/if}
    {#if selected.import_job}<p>
        {selected.import_job.status} / {selected.import_job.step ?? ''} / {selected.import_job
          .error ?? ''}
      </p>{/if}
    {#each selected.files as file (file.id)}<p>
        {file.filename} / {file.size_bytes} bytes / {file.status} / {file.sha256}
      </p>{/each}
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
    <button disabled={busy} on:click={() => selected && edit(selected.id, changelog)}
      >更新履歴保存</button
    >
    <div class="fixed-actions">
      {#each buttons as action (action)}
        <button disabled={busy} on:click={() => selected && execute(selected.id, action)}
          >{actionNames[action]}</button
        >
      {/each}
      {#if candidates[selected.platform]}<button
          disabled={busy}
          on:click={() => selected && rollback(selected.platform)}>戻す</button
        >{/if}
    </div>
    {#if candidates[selected.platform]}
      <p>
        戻し先：{candidates[selected.platform]?.version_name}
        / {candidates[selected.platform]?.file_present ? '即時' : '再取込'}
      </p>
    {/if}
  {/if}
</section>

<style>
  .fixed-actions {
    position: fixed;
    bottom: 0;
    left: 0;
    right: 0;
    display: flex;
    flex-wrap: wrap;
    gap: 8px;
    justify-content: center;
    padding: 12px;
    background: white;
    border-top: 1px solid #65758a;
    z-index: 2;
  }
  .fixed-actions button {
    min-height: 52px;
    flex: 1;
    max-width: 220px;
  }
</style>
