// 화면(DOM)과 Firebase 를 이어 주는 얇은 층. 흐름 판단은 auth-controller.js 가 한다.
import { APP_OPEN_URL, isAndroid, parseParams } from './auth-logic.js';
import { start } from './auth-controller.js';

const FIREBASE_VERSION = '10.14.1';
const APP_URL = `https://www.gstatic.com/firebasejs/${FIREBASE_VERSION}/firebase-app.js`;
const AUTH_URL = `https://www.gstatic.com/firebasejs/${FIREBASE_VERSION}/firebase-auth.js`;

const $ = (id) => document.getElementById(id);
const STATES = ['state-loading', 'state-verify', 'state-verified', 'state-reset', 'state-reset-done', 'state-error'];

function show(id) {
  for (const s of STATES) $(s).hidden = s !== id;
  const heading = $(id).querySelector('h1');
  if (heading) heading.focus({ preventScroll: true });   // 화면 낭독기가 새 화면을 읽도록
  window.scrollTo(0, 0);
}

function visibleSection() {
  return STATES.map($).find((el) => !el.hidden);
}

function setText(el, text) {
  el.textContent = text || '';
  el.hidden = !text;
}

const view = {
  showLoading() { show('state-loading'); },

  showVerifyReady({ email, onConfirm }) {
    $('verify-email').textContent = email;
    $('btn-verify').onclick = onConfirm;
    show('state-verify');
  },
  showVerifyDone() { show('state-verified'); },

  showResetForm({ email, onSubmit }) {
    $('reset-email').textContent = email;
    $('form-reset').onsubmit = (e) => {
      e.preventDefault();
      view.showFieldErrors({});
      onSubmit($('pw').value, $('pw2').value);
    };
    show('state-reset');
  },
  showResetDone() { show('state-reset-done'); },

  showError({ title, body, hint }) {
    $('error-title').textContent = title;
    $('error-body').textContent = body;
    setText($('error-hint'), hint);
    show('state-error');
  },

  /** { password, confirm, form } 중 있는 것만 표시하고 나머지는 지운다 */
  showFieldErrors({ password, confirm, form } = {}) {
    setText($('pw-error'), password);
    setText($('pw2-error'), confirm);
    $('pw').setAttribute('aria-invalid', password ? 'true' : 'false');
    $('pw2').setAttribute('aria-invalid', confirm ? 'true' : 'false');
    const section = visibleSection();
    const formError = section && section.querySelector('.form-error');
    if (formError) setText(formError, form);
    const firstInvalid = password ? $('pw') : confirm ? $('pw2') : null;
    if (firstInvalid) firstInvalid.focus();
  },

  /** 처리 중에는 버튼을 잠그고 문구를 바꾼다 */
  setBusy(busy) {
    for (const btn of document.querySelectorAll('[data-busy-label]')) {
      if (busy) {
        btn.dataset.label = btn.textContent;
        btn.textContent = btn.dataset.busyLabel;
      } else if (btn.dataset.label) {
        btn.textContent = btn.dataset.label;
      }
      btn.disabled = busy;
    }
  },
};

// 비밀번호 보기 / 숨기기
for (const toggle of document.querySelectorAll('[data-toggle]')) {
  toggle.addEventListener('click', () => {
    const input = $(toggle.dataset.toggle);
    const visible = input.type === 'text';
    input.type = visible ? 'password' : 'text';
    toggle.textContent = visible ? '보기' : '숨기기';
    toggle.setAttribute('aria-pressed', String(!visible));
  });
}

// 앱 열기 버튼은 안드로이드에서만 보인다 (앱이 안드로이드 전용)
const android = isAndroid(navigator.userAgent);
for (const link of document.querySelectorAll('.app-open')) {
  link.href = APP_OPEN_URL;
  link.hidden = !android;
}
for (const hint of document.querySelectorAll('.desktop-hint')) hint.hidden = android;

/** Firebase SDK 는 필요할 때만 불러온다. 메일 링크에 포함된 apiKey 로 초기화(공식 커스텀 핸들러 예제와 같은 방식) */
async function getClient(params) {
  const [{ initializeApp }, authSdk] = await Promise.all([import(APP_URL), import(AUTH_URL)]);
  const auth = authSdk.getAuth(initializeApp({ apiKey: params.apiKey }));
  return {
    checkActionCode: (code) => authSdk.checkActionCode(auth, code),
    applyActionCode: (code) => authSdk.applyActionCode(auth, code),
    verifyPasswordResetCode: (code) => authSdk.verifyPasswordResetCode(auth, code),
    confirmPasswordReset: (code, password) => authSdk.confirmPasswordReset(auth, code, password),
  };
}

start({ params: parseParams(window.location.search), view, getClient });
