import test from 'node:test';
import assert from 'node:assert/strict';
import {
  APP_OPEN_URL, errorMessage, errorView, isAndroid, isFinalError, maskEmail, modeOf, parseParams, validatePassword,
} from '../public/auth-logic.js';

test('parseParams: Firebase 링크의 값을 읽는다', () => {
  assert.deepEqual(parseParams('?mode=resetPassword&oobCode=AbC123&apiKey=KEY&lang=ko'),
    { mode: 'resetPassword', oobCode: 'AbC123', apiKey: 'KEY' });
  assert.deepEqual(parseParams(''), { mode: '', oobCode: '', apiKey: '' });
  assert.deepEqual(parseParams(undefined), { mode: '', oobCode: '', apiKey: '' });
  assert.equal(parseParams('?oobCode=a%2Bb').oobCode, 'a+b');
});

test('modeOf: 이메일 인증/비밀번호 재설정만 처리', () => {
  assert.equal(modeOf('verifyEmail'), 'verifyEmail');
  assert.equal(modeOf('resetPassword'), 'resetPassword');
  assert.equal(modeOf('recoverEmail'), 'unsupported');
  assert.equal(modeOf('verifyAndChangeEmail'), 'unsupported');
  assert.equal(modeOf(''), 'unsupported');
});

test('validatePassword: 8자 이상 + 영문 + 숫자', () => {
  assert.equal(validatePassword('abc12345'), null);
  assert.equal(validatePassword('Abcdef12'), null);
  assert.equal(validatePassword('비밀번호123456'), null);          // 한글도 글자로 인정
  assert.equal(validatePassword('abc1234'), '비밀번호는 8자 이상이어야 해요');  // 7자
  assert.equal(validatePassword(''), '비밀번호는 8자 이상이어야 해요');
  assert.equal(validatePassword(null), '비밀번호는 8자 이상이어야 해요');
  assert.equal(validatePassword(undefined), '비밀번호는 8자 이상이어야 해요');
  assert.equal(validatePassword('abcdefgh'), '영문과 숫자를 함께 사용해 주세요');
  assert.equal(validatePassword('12345678'), '영문과 숫자를 함께 사용해 주세요');
  assert.equal(validatePassword('        '), '영문과 숫자를 함께 사용해 주세요');
  assert.equal(validatePassword('!!!!!!!!'), '영문과 숫자를 함께 사용해 주세요');
});

test('maskEmail: 앞 2글자만 보이게 가린다', () => {
  assert.equal(maskEmail('seongbin@gmail.com'), 'se***@gmail.com');
  assert.equal(maskEmail('ab@x.com'), 'a***@x.com');
  assert.equal(maskEmail('a@x.com'), 'a***@x.com');
  assert.equal(maskEmail('noatsign'), 'noatsign');
  assert.equal(maskEmail('@x.com'), '@x.com');
  assert.equal(maskEmail(''), '');
  assert.equal(maskEmail(null), '');
  assert.equal(maskEmail(undefined), '');
});

test('isAndroid', () => {
  assert.equal(isAndroid('Mozilla/5.0 (Linux; Android 14; SM-S918N) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36'), true);
  assert.equal(isAndroid('Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X)'), false);
  assert.equal(isAndroid('Mozilla/5.0 (Windows NT 10.0; Win64; x64)'), false);
  assert.equal(isAndroid(undefined), false);
});

test('isFinalError: 다시 해도 소용없는 오류만 true', () => {
  for (const c of ['auth/expired-action-code', 'auth/invalid-action-code', 'auth/user-disabled', 'auth/user-not-found']) {
    assert.equal(isFinalError(c), true, c);
  }
  for (const c of ['auth/weak-password', 'auth/network-request-failed', 'auth/too-many-requests', undefined, '']) {
    assert.equal(isFinalError(c), false, String(c));
  }
});

test('오류 문구: 모든 경우에 한글 문구가 있다', () => {
  assert.equal(errorMessage('auth/weak-password'), '비밀번호가 너무 약해요. 더 복잡하게 설정해 주세요');
  assert.equal(errorMessage('auth/network-request-failed'), '네트워크 연결을 확인하고 다시 시도해 주세요');
  assert.equal(errorMessage('auth/too-many-requests'), '시도가 너무 많아요. 잠시 후 다시 시도해 주세요');
  assert.equal(errorMessage('something-else'), '문제가 생겼어요. 잠시 후 다시 시도해 주세요');
  assert.equal(errorMessage(undefined), '문제가 생겼어요. 잠시 후 다시 시도해 주세요');
  for (const c of ['auth/expired-action-code', 'auth/invalid-action-code', 'auth/user-disabled', 'auth/user-not-found',
    'auth/network-request-failed', 'invalid-link', undefined, 'x']) {
    const v = errorView(c);
    assert.ok(v.title.length > 0 && v.body.length > 0, String(c));
    assert.ok(!/[a-z]{4,}\//.test(v.title + v.body), '오류 코드가 화면에 그대로 노출되면 안 됨');
  }
  assert.notEqual(errorView('auth/expired-action-code').title, errorView('auth/invalid-action-code').title);
});

test('앱 열기 주소는 앱의 scheme/package 와 일치', () => {
  assert.equal(APP_OPEN_URL, 'intent://auth#Intent;scheme=savefood;package=com.savefood.app;end');
});

import { hintFor } from '../public/auth-logic.js';
test('hintFor: 작업에 맞는 해결 방법(앱의 실제 버튼 이름)', () => {
  assert.match(hintFor('resetPassword'), /비밀번호를 잊으셨나요/);
  assert.match(hintFor('verifyEmail'), /인증 메일 다시 보내기/);
  assert.equal(hintFor('unsupported'), '');
  assert.equal(hintFor(''), '');
});
