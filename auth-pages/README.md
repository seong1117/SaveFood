# 세이프 푸드 · 이메일 인증 / 비밀번호 재설정 페이지

메일 링크를 누르면 열리는 페이지를 앱 디자인(초록 `#2FCB71`, 둥근 카드, 52px 버튼)에 맞춰 직접 만든 것입니다.
Firebase 기본 페이지는 꾸밀 수 없어서, **Firebase Hosting(무료)에 이 페이지를 올리고 콘솔에서 "작업 URL"을 이 페이지로 바꿉니다.**

| 링크 종류 | 화면 |
|---|---|
| 이메일 인증 | 「이메일 인증하기」 버튼 → 완료 (링크 만료·이미 사용 시 안내) |
| 비밀번호 재설정 | 새 비밀번호 + 확인 입력 → 완료 (앱과 같은 규칙: 8자 이상, 영문+숫자) |

## 폴더

```
firebase.json          Hosting 설정 (보안 헤더 포함)
public/
  auth-action.html     화면 (여기를 Firebase 의 작업 URL 로 지정)
  auth-action.css      디자인 (맨 위 :root 의 색 변수만 바꿔도 전체 색이 바뀜)
  auth-logic.js        비밀번호 규칙 · 오류 문구 · 안내 문구
  auth-controller.js   처리 흐름 (Firebase 와 화면은 주입받음 → 테스트 가능)
  auth-action.js       화면 ↔ Firebase 연결
  index.html, favicon.svg
tests/                 자동 테스트 (npm test)
```

## 1. 배포 (처음 한 번)

```
npm install -g firebase-tools
firebase login
firebase use --add          # 앱에서 쓰는 Firebase 프로젝트를 선택
firebase deploy --only hosting
```

배포가 끝나면 `https://<프로젝트ID>.web.app/auth-action.html` 에서 열립니다.
(주소 뒤에 쿼리가 없으면 "링크를 열 수 없어요" 안내가 보이는 게 정상입니다.)

## 2. 콘솔에서 작업 URL 바꾸기 (템플릿마다 각각)

Firebase 콘솔 → **Authentication → Templates(템플릿)**

1. **이메일 주소 확인** → 연필(편집) → **작업 URL 맞춤설정** → `https://<프로젝트ID>.web.app/auth-action.html` → 저장
2. **비밀번호 재설정** → 같은 방법으로 같은 주소 저장
3. (선택) 같은 화면에서 언어를 한국어로, 발신자 이름을 「세이프 푸드」로, 제목·본문 문구를 다듬기

확인: **Authentication → Settings → 승인된 도메인**에 `<프로젝트ID>.web.app` 이 있어야 합니다 (기본으로 들어 있음).

> 이미 발송된 메일의 링크는 예전 주소(기본 페이지)로 연결됩니다. 설정을 바꾼 뒤 앱에서 새로 메일을 보내 확인하세요.

## 3. 「앱 열기」 버튼 (안드로이드)

완료 화면의 「앱 열기」가 동작하려면 앱 `AndroidManifest.xml` 의 `LoginActivity` 에 아래 intent-filter 를 추가합니다.
(안드로이드가 아니면 버튼 대신 "휴대폰의 세이프 푸드 앱을 열어 주세요" 문구가 나옵니다.)

```xml
<activity android:name=".auth.LoginActivity" android:exported="true" ...>
    <intent-filter> ... MAIN / LAUNCHER (기존 그대로) ... </intent-filter>

    <!-- 이메일 인증 · 비밀번호 재설정 페이지의 「앱 열기」 버튼 -->
    <intent-filter>
        <action android:name="android.intent.action.VIEW" />
        <category android:name="android.intent.category.DEFAULT" />
        <category android:name="android.intent.category.BROWSABLE" />
        <data android:scheme="savefood" android:host="auth" />
    </intent-filter>
</activity>
```

주소(`savefood://auth`, 패키지 `com.savefood.app`)는 `public/auth-logic.js` 의 `APP_OPEN_URL` 과 같아야 합니다.

## 4. 동작 방식과 보안 메모

- **이메일 인증은 버튼을 눌러야 완료됩니다.** 링크를 열자마자 인증하면 일부 메일 보안 검사기가 링크를 먼저 열어 일회용 코드를 써 버리기 때문입니다. 링크가 만료됐는지는 버튼을 보여주기 전에 미리 확인합니다(코드는 소모되지 않음).
- 화면의 이메일은 `se***@gmail.com` 처럼 가려서 보여줍니다.
- 링크의 코드가 다른 사이트로 새지 않도록 `Referrer-Policy: no-referrer`, 다른 사이트에 끼워 넣지 못하도록 `X-Frame-Options: DENY` 를 설정했습니다(`firebase.json`).
- Firebase 설정은 링크에 포함된 `apiKey` 로 초기화합니다(공식 커스텀 핸들러 예제와 같은 방식). 따로 키를 넣을 필요가 없습니다.
- 비밀번호 규칙은 앱의 `AuthValidator.password()` 와 같게 맞춰져 있습니다. 규칙을 바꾸면 앱과 `auth-logic.js` 의 `validatePassword()` 를 함께 수정하세요.

## 5. 테스트

```
npm test      # 단위 테스트 28개 (Node 만 있으면 됨)
```

로컬에서 모양만 보려면 `public/` 을 정적 서버로 열고
`/auth-action.html?mode=resetPassword&oobCode=x&apiKey=x` 로 접속하세요.
(실제 코드가 아니라서 "사용할 수 없는 링크예요" 화면이 나옵니다. 폼 화면은 실제 메일 링크로만 볼 수 있습니다.)

## 6. 인증 링크를 앱에서 열기 (앱 링크 / assetlinks)

메일의 링크(`https://<프로젝트ID>.firebaseapp.com/__/auth/action?...`)를 눌렀을 때 브라우저가 아니라
**앱의 인증 화면(AuthActionActivity)** 이 열리게 하는 설정입니다. 두 가지가 모두 맞아야 합니다.

1. 앱 `AndroidManifest.xml` 의 `AuthActionActivity` 호스트 = **`<프로젝트ID>.firebaseapp.com`**
   (이 프로젝트는 `savefood-d76de.firebaseapp.com`. `google-services.json` 의 `project_id` 와 같아야 함)
2. 그 도메인의 **`/.well-known/assetlinks.json`** 에 앱의 패키지명과 **서명 인증서 지문(SHA-256)** 이 들어 있을 것
   → 안드로이드가 앱을 설치할 때 이 파일을 읽어 "이 도메인은 이 앱의 것"이라고 확인(`autoVerify`)합니다.

### 설정 순서

```
cd SaveFood/auth-pages
./tools/make-assetlinks.sh          # 이 PC 의 디버그 키로 public/.well-known/assetlinks.json 생성
firebase deploy --only hosting      # 배포
```

- 브라우저에서 `https://savefood-d76de.firebaseapp.com/.well-known/assetlinks.json` 을 열어 내용이 보이면 배포 성공입니다.
- **지문은 앱을 빌드한 PC 마다 다릅니다.** 다른 팀원의 PC 에서 설치한 앱도 열리게 하려면 그 팀원의 지문을 인자로 추가하세요.
  (팀원 PC 에서 `./tools/make-assetlinks.sh` 를 한 번 실행하면 화면에 지문이 출력됩니다.)
  ```
  ./tools/make-assetlinks.sh AA:BB:...:FF 11:22:...:EE
  ```
- 릴리스 서명(또는 Play 앱 서명)으로 배포할 때는 그 인증서의 SHA-256 도 함께 넣어야 합니다.
- `firebase.json` 에서 `ignore` 의 `**/.*` 를 뺀 것은 `.well-known` 폴더가 배포에서 제외되지 않게 하기 위해서이고,
  `appAssociation: NONE` 은 Firebase 가 같은 이름의 파일을 자동으로 만들어 덮어쓰지 않게 하기 위해서입니다.

### 앱 쪽 확인 (adb)

앱을 **다시 설치**하거나 아래 명령으로 재검증을 요청합니다 (Android 12 이상). `adb` 는 보통 `~/Android/Sdk/platform-tools/adb` 에 있습니다.

```
adb shell pm verify-app-links --re-verify com.savefood.app    # 재검증 요청 (1분쯤 기다리기)
adb shell pm get-app-links com.savefood.app                   # 결과 확인
```

결과에서 `savefood-d76de.firebaseapp.com: verified` 가 보이면 성공입니다. (`none`·`legacy_failure` 등이면 실패)

앱이 링크를 받을 준비가 됐는지는 검증과 별개로 아래로 바로 확인할 수 있습니다. 가짜 코드라서 **앱의 인증 화면이 열리고 "실패" 안내가 나오면 정상**입니다.

```
adb shell am start -a android.intent.action.VIEW \
  -d "https://savefood-d76de.firebaseapp.com/__/auth/action?mode=verifyEmail&oobCode=test" com.savefood.app
```

### 안 될 때

| 증상 | 확인할 것 |
|---|---|
| assetlinks.json 주소가 404 | `firebase.json` 이 새 내용인지, 배포를 다시 했는지, 파일이 `public/.well-known/` 에 있는지 |
| `verified` 가 아님 | 지문이 **지금 설치된 앱의 서명**과 같은지 (다른 PC 에서 빌드했거나 릴리스 서명이면 지문이 다름) |
| 위 `am start` 로도 앱이 안 열림 | 매니페스트 호스트·`pathPrefix` 오타, 앱이 최신으로 설치됐는지 |
| `verified` 인데 메일 앱에서는 브라우저가 열림 | 메일 앱이 링크를 앱 내 브라우저로 여는 경우입니다. 링크를 길게 눌러 Chrome 으로 열거나 다른 메일 앱으로 확인 |
| Android 11 이하 | 검증이 안 되면 "연결 프로그램 선택" 창이 뜰 수 있음 (세이프 푸드를 고르면 됨) |
| Android 12 이상에서 검증 없이 먼저 써 보기 | 설정 → 앱 → 세이프 푸드 → **기본값으로 열기** → 지원되는 링크 열기 켜기 → 링크 추가에서 `savefood-d76de.firebaseapp.com` 선택 (기기마다 메뉴 이름이 조금 다름) |
