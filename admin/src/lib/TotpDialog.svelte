<script lang="ts">
  import { onMount } from 'svelte';
  import { confirmTotp, totpRequest, errorMessage } from './session';
  import { validTotp } from './model';
  import { AdminError } from './api';
  import { goto } from '$app/navigation';
  let code = '';
  let error = '';
  let pending = false;
  let dialog: HTMLDialogElement;
  onMount(() => {
    dialog.showModal();
  });
  function cancel() {
    const current = $totpRequest;
    totpRequest.set(null);
    current?.reject(Error('操作を取り消しました'));
  }
  async function submit() {
    if (!validTotp(code) || pending) return;
    pending = true;
    error = '';
    try {
      await confirmTotp(code);
      const current = $totpRequest;
      totpRequest.set(null);
      current?.resolve();
    } catch (e) {
      error = errorMessage(e);
      if (e instanceof AdminError && e.code === 'unauthenticated') {
        cancel();
        await goto('/admin/login');
      }
    } finally {
      pending = false;
      code = '';
    }
  }
</script>

<dialog bind:this={dialog} on:cancel|preventDefault={cancel} aria-labelledby="totp-title">
  <form on:submit|preventDefault={submit}>
    <h2 id="totp-title">TOTP再入力</h2>
    <p>危険操作を実行するにはTOTPで確認してください。</p>
    <label
      >TOTP<input
        bind:value={code}
        inputmode="numeric"
        autocomplete="one-time-code"
        maxlength="6"
      /></label
    >
    {#if error}<p role="alert">{error}</p>{/if}
    <button disabled={pending || !validTotp(code)}>確認</button>
    <button type="button" disabled={pending} on:click={cancel}>取消</button>
  </form>
</dialog>

<style>
  dialog {
    max-width: min(420px, 95vw);
    border: 1px solid var(--c-line-strong);
    border-radius: 12px;
  }
  dialog::backdrop {
    background: color-mix(in srgb, var(--c-ink) 55%, transparent);
  }
</style>
