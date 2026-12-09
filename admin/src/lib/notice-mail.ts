import type { NoticeKind } from './types';

export function canSendNotice(kind: NoticeKind) {
  return ['new', 'update', 'sale', 'important'].includes(kind);
}

export function noticeEmailInput(kind: NoticeKind, checked: boolean, editing: boolean) {
  return editing ? {} : { send_email: canSendNotice(kind) && checked };
}
