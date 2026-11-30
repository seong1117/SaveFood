import test from 'node:test';
import assert from 'node:assert/strict';
import { start } from '../public/auth-controller.js';

/** 화면에서 일어난 일을 기록하는 가짜 view */
function makeView() {
  const log = [];
  const view = {
    log,
    handlers: {},
    showLoading: () => log.push(['loading']),
    showVerifyReady: ({ email, onConfirm }) => { view.handlers.confirm = onConfirm; log.push(['verifyReady', email]); },
    showVerifyDone: () => log.push(['verifyDone']),
    showResetForm: ({ email, onSubmit }) => { view.handlers.submit = onSubmit; log.push(['resetForm', email]); },
    showResetDone: () => log.push(['resetDone']),
    showError: (e) => { view.lastError = e; log.push(['error', e.title]); },
    showFieldErrors: (e) => log.push(['fieldErrors', e]),
    setBusy: (b) => log.push(['busy', b]),
  };
  return view;
}

/** 호출을 기록하고 지정한 결과/오류를 돌려주는 가짜 Firebase client */
function makeClient(overrides = {}) {
  const calls = [];
  const client = {
    calls,
    checkActionCode: async (c) => { calls.push(['check', c]); return { data: { email: 'seongbin@gmail.com' } }; },
    applyActionCode: async (c) => { calls.push(['apply', c]); },
    verifyPasswordResetCode: async (c) => { calls.push(['verifyReset', c]); return 'seongbin@gmail.com'; },
    confirmPasswordReset: async (c, pw) => { calls.push(['confirm', c, pw]); },
    ...overrides,
  };
  return client;
}
const fail = (code) => async () => { throw Object.assign(new Error('x'), { code }); };
const names = (view) => view.log.map((l) => l[0]);

async function run(params, client, opts = {}) {
  const view = makeView();
  let getClientCalls = 0;
  await start({ params, view, getClient: async () => { getClientCalls++; if (opts.clientError) throw new Error('net'); return client; } });
  return { view, getClientCalls: () => getClientCalls };
}

// ---------- 잘못된 진입 ----------
test('지원하지 않는 mode → 안내 화면, Firebase 를 부르지 않음', async () => {
  const { view, getClientCalls } = await run({ mode: 'recoverEmail', oobCode: 'x', apiKey: 'k' }, makeClient());
  assert.deepEqual(names(view), ['error']);
  assert.equal(getClientCalls(), 0);
});
test('oobCode 없음 → 안내 화면', async () => {
  const { view, getClientCalls } = await run({ mode: 'verifyEmail', oobCode: '', apiKey: 'k' }, makeClient());
  assert.deepEqual(names(view), ['error']);
  assert.equal(getClientCalls(), 0);
});
test('SDK 를 불러오지 못하면(네트워크) 안내 화면', async () => {
  const { view } = await run({ mode: 'verifyEmail', oobCode: 'x', apiKey: 'k' }, makeClient(), { clientError: true });
  assert.deepEqual(view.log, [['loading'], ['error', '네트워크에 연결할 수 없어요']]);
});

// ---------- 이메일 인증 ----------
test('이메일 인증: 링크만 열어서는 인증하지 않고, 버튼을 눌러야 인증한다', async () => {
  const client = makeClient();
  const { view } = await run({ mode: 'verifyEmail', oobCode: 'CODE', apiKey: 'k' }, client);
  assert.deepEqual(view.log, [['loading'], ['verifyReady', 'se***@gmail.com']]);
  assert.deepEqual(client.calls, [['check', 'CODE']], '버튼 전에는 applyActionCode 를 부르면 안 됨(메일 보안 검사기 대비)');

  await view.handlers.confirm();
  assert.deepEqual(client.calls, [['check', 'CODE'], ['apply', 'CODE']]);
  assert.deepEqual(view.log.slice(2), [['busy', true], ['busy', false], ['verifyDone']]);
});
test('이메일 인증: 링크가 만료되면 버튼 없이 바로 안내', async () => {
  const client = makeClient({ checkActionCode: fail('auth/expired-action-code') });
  const { view } = await run({ mode: 'verifyEmail', oobCode: 'x', apiKey: 'k' }, client);
  assert.deepEqual(view.log, [['loading'], ['error', '링크가 만료되었어요']]);
});
test('이메일 인증: 이미 사용한 링크', async () => {
  const client = makeClient({ checkActionCode: fail('auth/invalid-action-code') });
  const { view } = await run({ mode: 'verifyEmail', oobCode: 'x', apiKey: 'k' }, client);
  assert.deepEqual(view.log, [['loading'], ['error', '사용할 수 없는 링크예요']]);
});
test('이메일 인증: 버튼을 누르는 사이 링크가 만료되면 안내 화면', async () => {
  const client = makeClient({ applyActionCode: fail('auth/expired-action-code') });
  const { view } = await run({ mode: 'verifyEmail', oobCode: 'x', apiKey: 'k' }, client);
  await view.handlers.confirm();
  assert.deepEqual(view.log.slice(2), [['busy', true], ['busy', false], ['error', '링크가 만료되었어요']]);
});
test('이메일 인증: 네트워크 오류는 화면을 유지한 채 다시 시도할 수 있게 문구만 표시', async () => {
  const client = makeClient({ applyActionCode: fail('auth/network-request-failed') });
  const { view } = await run({ mode: 'verifyEmail', oobCode: 'x', apiKey: 'k' }, client);
  await view.handlers.confirm();
  assert.deepEqual(view.log.slice(2), [['busy', true], ['busy', false],
    ['fieldErrors', { form: '네트워크 연결을 확인하고 다시 시도해 주세요' }]]);
});

// ---------- 비밀번호 재설정 ----------
const RESET = { mode: 'resetPassword', oobCode: 'RCODE', apiKey: 'k' };

test('비밀번호 재설정: 코드 확인 후 폼 표시(이메일은 가려서)', async () => {
  const client = makeClient();
  const { view } = await run(RESET, client);
  assert.deepEqual(view.log, [['loading'], ['resetForm', 'se***@gmail.com']]);
  assert.deepEqual(client.calls, [['verifyReset', 'RCODE']]);
});
test('비밀번호 재설정: 만료된 링크는 폼 없이 안내', async () => {
  const client = makeClient({ verifyPasswordResetCode: fail('auth/expired-action-code') });
  const { view } = await run(RESET, client);
  assert.deepEqual(view.log, [['loading'], ['error', '링크가 만료되었어요']]);
});
test('비밀번호 재설정: 입력 검증 실패 시 서버를 부르지 않는다', async () => {
  const cases = [
    ['short1', 'short1', { password: '비밀번호는 8자 이상이어야 해요' }],
    ['abcdefgh', 'abcdefgh', { password: '영문과 숫자를 함께 사용해 주세요' }],
    ['abc12345', 'abc12346', { confirm: '새 비밀번호가 일치하지 않아요' }],
    ['abc', 'abd', { password: '비밀번호는 8자 이상이어야 해요', confirm: '새 비밀번호가 일치하지 않아요' }],
  ];
  for (const [pw, pw2, expected] of cases) {
    const client = makeClient();
    const { view } = await run(RESET, client);
    await view.handlers.submit(pw, pw2);
    assert.deepEqual(view.log.slice(2), [['fieldErrors', expected]], pw + '/' + pw2);
    assert.deepEqual(client.calls, [['verifyReset', 'RCODE']], '검증 실패인데 confirmPasswordReset 이 불림');
  }
});
test('비밀번호 재설정: 성공', async () => {
  const client = makeClient();
  const { view } = await run(RESET, client);
  await view.handlers.submit('abc12345', 'abc12345');
  assert.deepEqual(client.calls, [['verifyReset', 'RCODE'], ['confirm', 'RCODE', 'abc12345']]);
  assert.deepEqual(view.log.slice(2), [['busy', true], ['busy', false], ['resetDone']]);
});
test('비밀번호 재설정: 서버가 약한 비밀번호로 거절 → 비밀번호 칸에 오류', async () => {
  const client = makeClient({ confirmPasswordReset: fail('auth/weak-password') });
  const { view } = await run(RESET, client);
  await view.handlers.submit('abc12345', 'abc12345');
  assert.deepEqual(view.log.slice(2), [['busy', true], ['busy', false],
    ['fieldErrors', { password: '비밀번호가 너무 약해요. 더 복잡하게 설정해 주세요' }]]);
});
test('비밀번호 재설정: 제출 중 링크 만료 → 안내 화면', async () => {
  const client = makeClient({ confirmPasswordReset: fail('auth/expired-action-code') });
  const { view } = await run(RESET, client);
  await view.handlers.submit('abc12345', 'abc12345');
  assert.deepEqual(view.log.slice(2), [['busy', true], ['busy', false], ['error', '링크가 만료되었어요']]);
});
test('비밀번호 재설정: 네트워크 오류는 폼을 유지', async () => {
  const client = makeClient({ confirmPasswordReset: fail('auth/network-request-failed') });
  const { view } = await run(RESET, client);
  await view.handlers.submit('abc12345', 'abc12345');
  assert.deepEqual(view.log.slice(2), [['busy', true], ['busy', false],
    ['fieldErrors', { form: '네트워크 연결을 확인하고 다시 시도해 주세요' }]]);
});
test('비밀번호 재설정: 예상 못 한 오류도 코드가 아닌 한글 문구로', async () => {
  const client = makeClient({ confirmPasswordReset: async () => { throw new Error('boom'); } });
  const { view } = await run(RESET, client);
  await view.handlers.submit('abc12345', 'abc12345');
  assert.deepEqual(view.log.slice(2).pop(), ['fieldErrors', { form: '문제가 생겼어요. 잠시 후 다시 시도해 주세요' }]);
});

// ---------- 오류 화면의 해결 방법 안내 ----------
test('오류 화면: 비밀번호 재설정이면 비밀번호 찾기 안내', async () => {
  const client = makeClient({ verifyPasswordResetCode: fail('auth/expired-action-code') });
  const { view } = await run(RESET, client);
  assert.match(view.lastError.hint, /비밀번호를 잊으셨나요/);
});
test('오류 화면: 이메일 인증이면 인증 메일 재발송 안내', async () => {
  const client = makeClient({ checkActionCode: fail('auth/expired-action-code') });
  const { view } = await run({ mode: 'verifyEmail', oobCode: 'x', apiKey: 'k' }, client);
  assert.match(view.lastError.hint, /인증 메일 다시 보내기/);
});
test('오류 화면: 알 수 없는 주소는 안내 문구 없이(설명만)', async () => {
  const { view } = await run({ mode: '', oobCode: '', apiKey: '' }, makeClient());
  assert.equal(view.lastError.hint, '');
  assert.ok(view.lastError.body.length > 0);
});
