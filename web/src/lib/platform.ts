export function launcherStore(config?: { published: boolean; store_url: string }) {
  if (config?.published !== true || typeof config.store_url !== 'string') return null;
  return /^https:\/\/apps\.microsoft\.com\/detail\/[A-Za-z0-9]+$/.test(config.store_url)
    ? config.store_url
    : null;
}

export function openProduct(slug: string) {
  if (!/^[a-z0-9-]+$/.test(slug)) return null;
  return {
    android: '/get-app?app=' + slug,
    windows: 'penaceoc://app/' + slug,
    intent: 'intent://app/' + slug + '#Intent;scheme=astore;package=com.arunhistory.store;end',
  };
}

export function factorDigits(code: string, allowRecovery = true) {
  if (/^\d{6}$/.test(code)) return code;
  return allowRecovery && /^\d{4}-?\d{4}$/.test(code) ? code.replace('-', '') : null;
}

export function resetFactor(code: string) {
  if (code === '') return {};
  const digits = factorDigits(code);
  if (!digits) return null;
  return digits.length === 8 ? { recovery_code: digits } : { totp_code: digits };
}
