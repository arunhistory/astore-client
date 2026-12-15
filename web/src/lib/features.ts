import { writable } from 'svelte/store';
import { api } from './api';

export interface PublicConfig {
  store_name: string;
  signup_enabled: boolean;
  google_login_enabled: boolean;
  mail_enabled: boolean;
  host: string;
}
export const publicConfig = writable<PublicConfig>({
  store_name: '',
  signup_enabled: false,
  google_login_enabled: false,
  mail_enabled: false,
  host: '',
});
// 表示名と機能フラグは同じ公開設定から取得する。
export async function loadPublicConfig(send: typeof api = api) {
  const config = await send<PublicConfig>('/v1/config');
  publicConfig.set(config);
  return config;
}
export const signupClosed = 'ただいま新規登録を受け付けていません';
export const mailUnavailable = 'メール機能は現在利用できません';
export function featureVisibility(config: PublicConfig) {
  return {
    signup: config.signup_enabled,
    google: config.google_login_enabled,
    resend: config.mail_enabled,
  };
}
