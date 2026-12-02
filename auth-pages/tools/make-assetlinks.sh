#!/usr/bin/env bash
# 안드로이드 앱 링크 검증용 assetlinks.json 만들기
#
# 인증·비밀번호 재설정 링크(https://<프로젝트ID>.firebaseapp.com/__/auth/action)가 브라우저가 아니라
# 앱에서 열리려면, 안드로이드가 "이 도메인은 이 앱의 것"임을 확인할 수 있어야 한다.
# 이 스크립트는 앱의 서명 인증서 지문(SHA-256)을 읽어 public/.well-known/assetlinks.json 을 만든다.
#
# 사용법 (auth-pages 폴더에서):
#   ./tools/make-assetlinks.sh                      # 이 PC 의 디버그 키로 만든 앱(Android Studio 로 실행한 앱)
#   ./tools/make-assetlinks.sh AA:BB:...:FF         # 팀원/릴리스 지문을 함께 추가 (여러 개 가능)
#   ./tools/make-assetlinks.sh --no-debug AA:BB:... # 이 PC 의 디버그 키는 빼고 지정한 지문만
#
# 환경 변수: APP_PACKAGE(기본 com.savefood.app), DEBUG_KEYSTORE(기본 ~/.android/debug.keystore)
set -euo pipefail

PACKAGE="${APP_PACKAGE:-com.savefood.app}"
KEYSTORE="${DEBUG_KEYSTORE:-$HOME/.android/debug.keystore}"
HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
OUT="$HERE/../public/.well-known/assetlinks.json"
FP_REGEX='^([0-9A-F]{2}:){31}[0-9A-F]{2}$'

use_debug=1
fingerprints=()
add_fp() {   # 대문자로 바꾸고 형식 검사, 중복은 한 번만
  local fp; fp="$(printf '%s' "$1" | tr -d '[:space:]' | tr 'a-f' 'A-F')"
  if [[ ! "$fp" =~ $FP_REGEX ]]; then
    echo "오류: SHA-256 지문 형식이 아니에요: $1" >&2
    echo "      예) AA:BB:CC:... (32쌍의 16진수를 콜론으로 이은 값)" >&2
    exit 2
  fi
  local x; for x in "${fingerprints[@]:-}"; do [[ "$x" == "$fp" ]] && return 0; done
  fingerprints+=("$fp")
}

extra=()
for arg in "$@"; do
  case "$arg" in
    --no-debug) use_debug=0 ;;
    -h|--help) sed -n '2,15p' "$0"; exit 0 ;;
    *) extra+=("$arg") ;;
  esac
done

find_keytool() {
  if command -v keytool >/dev/null 2>&1; then command -v keytool; return 0; fi
  if [[ -n "${JAVA_HOME:-}" && -x "$JAVA_HOME/bin/keytool" ]]; then echo "$JAVA_HOME/bin/keytool"; return 0; fi
  local c
  for c in /opt/android-studio*/jbr/bin/keytool /usr/local/android-studio*/jbr/bin/keytool \
           "$HOME"/android-studio*/jbr/bin/keytool /snap/android-studio/current/android-studio/jbr/bin/keytool \
           "/Applications/Android Studio.app/Contents/jbr/Contents/Home/bin/keytool"; do
    [[ -x "$c" ]] && { echo "$c"; return 0; }
  done
  return 1
}

if [[ $use_debug -eq 1 ]]; then
  if [[ ! -f "$KEYSTORE" ]]; then
    if [[ ${#extra[@]} -eq 0 ]]; then
      echo "오류: 디버그 키스토어가 없어요: $KEYSTORE" >&2
      echo "      Android Studio 에서 앱을 한 번 실행하면 만들어져요. 다른 위치라면 DEBUG_KEYSTORE=경로 로 알려 주세요." >&2
      exit 1
    fi
    echo "알림: 디버그 키스토어가 없어 건너뛰어요 ($KEYSTORE)" >&2
  else
    KEYTOOL="$(find_keytool)" || {
      echo "오류: keytool 을 찾지 못했어요. JDK 또는 Android Studio 가 필요해요." >&2
      echo "      (Android Studio 터미널에서 실행하거나, Gradle 의 signingReport 로 SHA-256 을 확인해 인자로 넘겨도 돼요)" >&2
      exit 1
    }
    # -J-Duser.language=en : 한국어 환경에서도 'SHA256:' 라벨이 같게 나오도록 영어로 고정
    raw="$("$KEYTOOL" -J-Duser.language=en -list -v -alias androiddebugkey -keystore "$KEYSTORE" \
            -storepass android -keypass android 2>/dev/null | grep -iE 'SHA-?256:' | head -1 || true)"
    fp="${raw#*:}"                       # "SHA256: AA:BB:.." → " AA:BB:.."
    [[ -n "$raw" ]] || { echo "오류: 키스토어에서 SHA-256 지문을 읽지 못했어요 ($KEYSTORE)" >&2; exit 1; }
    add_fp "$fp"
  fi
fi
for e in "${extra[@]:-}"; do [[ -n "$e" ]] && add_fp "$e"; done

if [[ ${#fingerprints[@]} -eq 0 ]]; then
  echo "오류: 넣을 지문이 없어요." >&2
  exit 1
fi

mkdir -p "$(dirname "$OUT")"
{
  echo '['
  echo '  {'
  echo '    "relation": ["delegate_permission/common.handle_all_urls"],'
  echo '    "target": {'
  echo '      "namespace": "android_app",'
  echo "      \"package_name\": \"$PACKAGE\","
  echo '      "sha256_cert_fingerprints": ['
  n=${#fingerprints[@]}
  for i in "${!fingerprints[@]}"; do
    sep=','; [[ $((i + 1)) -eq $n ]] && sep=''
    echo "        \"${fingerprints[$i]}\"$sep"
  done
  echo '      ]'
  echo '    }'
  echo '  }'
  echo ']'
} > "$OUT"

echo "assetlinks.json 을 만들었어요: $OUT"
echo "  패키지: $PACKAGE"
echo "  지문 ${n}개:"
printf '    %s\n' "${fingerprints[@]}"
echo
echo "다음 순서:"
echo "  1) firebase deploy --only hosting"
echo "  2) 브라우저에서 https://<프로젝트ID>.firebaseapp.com/.well-known/assetlinks.json 이 보이는지 확인"
echo "  3) 앱을 다시 설치(또는 adb shell pm verify-app-links --re-verify $PACKAGE)"
