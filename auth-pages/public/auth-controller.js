// 이메일 인증 / 비밀번호 재설정 흐름. Firebase(client)와 화면(view)을 주입받아서 Node 에서도 테스트할 수 있다.
//
// client: { checkActionCode(code), applyActionCode(code), verifyPasswordResetCode(code), confirmPasswordReset(code, pw) }
// view:   { showLoading, showVerifyReady({email,onConfirm}), showVerifyDone, showResetForm({email,onSubmit}),
//           showResetDone, showError({title,body}), showFieldErrors({password,confirm,form}), setBusy(bool) }

import { errorMessage, errorView, hintFor, isFinalError, maskEmail, modeOf, validatePassword } from './auth-logic.js';

export async function start({ params, view, getClient }) {
  const mode = modeOf(params.mode);
  if (mode === 'unsupported' || !params.oobCode) {
    view.showError(errorScreen('invalid-link', mode));
    return;
  }

  view.showLoading();
  let client;
  try {
    client = await getClient(params);
  } catch (e) {
    view.showError(errorScreen('auth/network-request-failed', mode));
    return;
  }

  if (mode === 'verifyEmail') await verifyEmailFlow(params.oobCode, client, view);
  else await resetPasswordFlow(params.oobCode, client, view);
}

/** 오류 화면 내용: 제목 + 설명 + (이 작업에 맞는) 해결 방법 한 줄 */
function errorScreen(code, mode) {
  return { ...errorView(code), hint: hintFor(mode) };
}

async function verifyEmailFlow(code, client, view) {
  const mode = 'verifyEmail';
  // 링크가 살아 있는지 먼저 확인한다 (코드를 소모하지 않음).
  let info;
  try {
    info = await client.checkActionCode(code);
  } catch (e) {
    view.showError(errorScreen(e && e.code, mode));
    return;
  }

  // 링크를 열자마자 인증하지 않고 버튼을 눌러야 인증한다:
  // 메일 보안 검사기가 링크를 먼저 열어 일회용 코드를 써 버리는 일을 막기 위해서다.
  view.showVerifyReady({
    email: maskEmail(info && info.data && info.data.email),
    onConfirm: async () => {
      view.setBusy(true);
      try {
        await client.applyActionCode(code);
        view.setBusy(false);
        view.showVerifyDone();
      } catch (e) {
        view.setBusy(false);
        if (isFinalError(e && e.code)) view.showError(errorScreen(e.code, mode));
        else view.showFieldErrors({ form: errorMessage(e && e.code) });
      }
    },
  });
}

async function resetPasswordFlow(code, client, view) {
  const mode = 'resetPassword';
  let email;
  try {
    email = await client.verifyPasswordResetCode(code);
  } catch (e) {
    view.showError(errorScreen(e && e.code, mode));
    return;
  }

  view.showResetForm({
    email: maskEmail(email),
    onSubmit: async (password, confirm) => {
      const errors = {};
      const passwordError = validatePassword(password);
      if (passwordError) errors.password = passwordError;
      if (password !== confirm) errors.confirm = '새 비밀번호가 일치하지 않아요';
      if (errors.password || errors.confirm) {
        view.showFieldErrors(errors);
        return;
      }

      view.setBusy(true);
      try {
        await client.confirmPasswordReset(code, password);
        view.setBusy(false);
        view.showResetDone();
      } catch (e) {
        view.setBusy(false);
        const c = e && e.code;
        if (isFinalError(c)) view.showError(errorScreen(c, mode));
        else if (c === 'auth/weak-password') view.showFieldErrors({ password: errorMessage(c) });
        else view.showFieldErrors({ form: errorMessage(c) });
      }
    },
  });
}
