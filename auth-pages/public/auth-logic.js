// 순수 함수 모음 — DOM·Firebase 에 의존하지 않아 브라우저와 Node 테스트에서 함께 쓴다.

/** 휴대폰의 세이프 푸드 앱을 여는 주소. 앱의 LoginActivity 에 같은 scheme 의 intent-filter 가 있어야 한다. */
export const APP_OPEN_URL = 'intent://auth#Intent;scheme=savefood;package=com.savefood.app;end';

/** Firebase 가 메일 링크에 붙여 주는 값: ?mode=...&oobCode=...&apiKey=... */
export function parseParams(search) {
  const p = new URLSearchParams(search || '');
  return {
    mode: p.get('mode') || '',
    oobCode: p.get('oobCode') || '',
    apiKey: p.get('apiKey') || '',
  };
}

/** 이 페이지가 처리하는 작업: 이메일 인증 / 비밀번호 재설정 */
export function modeOf(mode) {
  if (mode === 'verifyEmail') return 'verifyEmail';
  if (mode === 'resetPassword') return 'resetPassword';
  return 'unsupported';
}

/**
 * 비밀번호 규칙 — 앱의 AuthValidator.password() 와 같아야 한다 (8자 이상, 영문과 숫자 모두 포함).
 * 규칙을 바꾸면 앱과 이 파일을 함께 수정할 것. 오류가 없으면 null.
 */
export function validatePassword(pw) {
  if (typeof pw !== 'string' || pw.length < 8) return '비밀번호는 8자 이상이어야 해요';
  // 앱(Java)은 글자를 UTF-16 단위로 하나씩 검사하므로 똑같이 단위별로 검사한다.
  // (코드포인트로 검사하면 𝐀·𝟏 같은 특수 문자를 웹만 인정해서 앱과 결과가 달라진다)
  let letter = false;
  let digit = false;
  for (let i = 0; i < pw.length; i++) {
    const unit = pw[i];
    if (/\p{L}/u.test(unit)) letter = true;
    if (/\p{Nd}/u.test(unit)) digit = true;
  }
  if (!letter || !digit) return '영문과 숫자를 함께 사용해 주세요';
  return null;
}

/** 링크를 연 사람 화면에 이메일을 그대로 보이지 않도록 가린다: seongbin@gmail.com → se***@gmail.com */
export function maskEmail(email) {
  if (typeof email !== 'string') return '';
  const at = email.indexOf('@');
  if (at < 1) return email;
  const local = email.slice(0, at);
  const keep = local.length <= 2 ? 1 : 2;
  return local.slice(0, keep) + '***' + email.slice(at);
}

export function isAndroid(userAgent) {
  return /Android/i.test(userAgent || '');
}

/** 다시 시도해도 소용없는 오류(링크 만료·사용됨 등) — 폼 대신 안내 화면을 보여준다. */
export function isFinalError(code) {
  return ['auth/expired-action-code', 'auth/invalid-action-code', 'auth/user-disabled', 'auth/user-not-found']
    .includes(code);
}

const MESSAGES = {
  'auth/weak-password': '비밀번호가 너무 약해요. 더 복잡하게 설정해 주세요',
  'auth/network-request-failed': '네트워크 연결을 확인하고 다시 시도해 주세요',
  'auth/too-many-requests': '시도가 너무 많아요. 잠시 후 다시 시도해 주세요',
};

/** 폼 아래에 보여줄 짧은 오류 문구 */
export function errorMessage(code) {
  return MESSAGES[code] || '문제가 생겼어요. 잠시 후 다시 시도해 주세요';
}

/** 안내 화면(제목 + 설명) */
export function errorView(code) {
  switch (code) {
    case 'auth/expired-action-code':
      return { title: '링크가 만료되었어요', body: '메일의 링크는 일정 시간이 지나면 사용할 수 없어요. 앱에서 메일을 다시 요청해 주세요.' };
    case 'auth/invalid-action-code':
      return { title: '사용할 수 없는 링크예요', body: '이미 사용했거나 올바르지 않은 링크예요. 앱에서 메일을 다시 요청해 주세요.' };
    case 'auth/user-disabled':
      return { title: '사용이 중지된 계정이에요', body: '문의가 필요하면 앱의 안내를 확인해 주세요.' };
    case 'auth/user-not-found':
      return { title: '계정을 찾을 수 없어요', body: '탈퇴했거나 삭제된 계정일 수 있어요. 앱에서 다시 가입해 주세요.' };
    case 'auth/network-request-failed':
      return { title: '네트워크에 연결할 수 없어요', body: '연결을 확인한 뒤 링크를 다시 열어 주세요.' };
    default:
      return { title: '링크를 열 수 없어요', body: '주소가 올바르지 않거나 문제가 생겼어요. 메일의 링크를 다시 눌러 보거나 앱에서 메일을 다시 요청해 주세요.' };
  }
}

/** 오류 화면 아래에 보여줄 "어떻게 하면 되는지" 한 줄 (앱의 실제 버튼 이름과 같게 쓴다) */
export function hintFor(mode) {
  if (mode === 'resetPassword') return '앱 로그인 화면의 「비밀번호를 잊으셨나요?」를 눌러 메일을 다시 받아 주세요.';
  if (mode === 'verifyEmail') return '앱 계정 관리의 「인증 메일 다시 보내기」를 눌러 주세요.';
  return '';
}
