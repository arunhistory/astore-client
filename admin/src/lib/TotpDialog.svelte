<script lang="ts">
 import {validTotp,needsTotpAgain} from './model';import {AdminError} from './api';import {onMount,createEventDispatcher} from 'svelte';
 export let title:string;export let execute:(code:string)=>Promise<void>;let code='',error='',pending=false,dialog:HTMLDialogElement;
 const dispatch=createEventDispatcher<{close:void;done:void;expired:void}>();
 onMount(()=>{dialog.showModal();return()=>{if(dialog.open)dialog.close()}});
 async function submit(){if(pending||!validTotp(code))return;pending=true;error='';try{await execute(code);dispatch('done');}catch(e){if(e instanceof AdminError&&e.status===401){dispatch('expired');return;}error=e instanceof AdminError&&needsTotpAgain(e.status)?'認証できませんでした。TOTPを再入力してください':e instanceof Error?e.message:'通信エラー';}finally{code='';pending=false;}}
</script>
<dialog bind:this={dialog} on:cancel|preventDefault={()=>{if(!pending)dispatch('close')}} aria-labelledby="totp-title"><form on:submit|preventDefault={submit}><h2 id="totp-title">{title}の確認</h2><p>操作を実行するにはTOTPを再入力してください。</p><label>TOTP<input bind:value={code} inputmode="numeric" autocomplete="one-time-code" maxlength="6" required></label>{#if error}<p role="alert" class="error">{error}</p>{/if}<button disabled={pending||!validTotp(code)}>実行</button> <button type="button" disabled={pending} on:click={()=>dispatch('close')}>取消</button></form></dialog>
<style>dialog{max-width:min(420px,95vw);border:1px solid #65758a;border-radius:12px}dialog::backdrop{background:#0008}</style>