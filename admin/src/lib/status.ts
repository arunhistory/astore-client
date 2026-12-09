export function statusColors(state: string): [string, string] {
  switch (state) {
    case 'imported':
    case 'verified':
      return ['--c-field', '--c-ink-2'];
    case 'testing':
      return ['--c-primary-soft', '--c-primary-strong'];
    case 'rolling':
      return ['--c-warn-bg', '--c-warn'];
    case 'live':
    case 'active':
    case 'closed':
      return ['--c-success-bg', '--c-success'];
    case 'halted':
    case 'rejected':
    case 'critical':
    case 'high':
    case 'delete_pending':
      return ['--c-danger-bg', '--c-danger'];
    case 'superseded':
      return ['--c-field', '--c-muted'];
    case 'warn':
    case 'waiting':
      return ['--c-warn-bg', '--c-warn'];
    default:
      return ['--c-field', '--c-ink-2'];
  }
}

