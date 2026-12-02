package com.savefood.app.ui.scan;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.savefood.app.data.GroqChat;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 스캔 OCR 원문을 Groq AI로 정리한다.
 *  - 가격표·포장지: 가격·행사 문구·바코드 같은 잡음을 빼고 오타를 고쳐 식품명 1개 + 보관 장소
 *  - 영수증: 식품 줄만 골라 잘린·틀린 품명을 고치고 수량과 함께 돌려줌
 * 기계 파서(PriceTagParser·ReceiptParser) 결과를 "참고 후보"로 같이 보내고,
 * 응답은 여기서 다시 검사한다. 결과는 항상 "추정"이며 화면에서 사용자가 확인한다.
 */
public class ScanAiClient {

    public interface Callback<T> {
        void onSuccess(T result);       // 메인 스레드에서 호출
        void onError(String message);   // 메인 스레드에서 호출 (사용자에게 보여 줄 문구)
    }

    /** 어디를 찍었는지 (프롬프트 설명만 다름) */
    public enum Source { PRICE_TAG, PACKAGE }

    /** 정리된 상품 하나 */
    public static final class Product {
        public final String name;
        @Nullable public final String location;   // 냉장실·냉동실·실온, 모르면 null
        public final List<String> alternatives;  // 헷갈리는 다른 후보(최대 3개)

        Product(String name, @Nullable String location, List<String> alternatives) {
            this.name = name;
            this.location = location;
            this.alternatives = alternatives;
        }
    }

    static final int MAX_NAME_LENGTH = 30;
    static final int MAX_ALTERNATIVES = 3;
    static final int MAX_QUANTITY = 99;
    /** 요청 길이 제한(영수증이 길어도 품목 부분은 충분히 들어감) */
    static final int MAX_OCR_CHARS = 3000;
    private static final String[] LOCATIONS = {"냉장실", "냉동실", "실온"};

    static final String PRODUCT_PROMPT = """
            너는 마트 가격표나 식품 포장지를 OCR로 읽은 글자를 정리하는 도우미야.
            OCR 원문에는 가격, 할인·행사 문구, 바코드·숫자, 원산지, 영양 정보, 회사 정보 같은 불필요한 글자와
            OCR 오타(모양이 비슷한 글자 혼동, 띄어쓰기 오류, 잘리거나 나뉜 글자)가 섞여 있어.
            원문에서 상품 하나를 찾아 아래 JSON 형식으로만 답해. 다른 문장은 쓰지 마.

            {
              "name": "식품명 (용량)",
              "storage": "냉장실" | "냉동실" | "실온",
              "alternatives": ["오타 때문에 헷갈리는 다른 식품명"]
            }

            규칙:
            - name은 냉장고 목록에서 알아보기 쉬운 일반 식품명으로 한국어로 써.
              브랜드명, 광고 문구, "신선한"·"국산"·"친환경" 같은 수식어는 빼.
              (예: "서울우유 나100% 1000ml" → "우유 (1L)", "무농약 깐마늘 200g 3,980원" → "깐마늘 (200g)")
            - 용량·중량·개수가 원문에 있으면 괄호 안에 붙이고, 없으면 붙이지 마. 원문에 없는 용량을 지어내지 마.
            - OCR 오타는 글자 모양과 문맥으로 고쳐. (예: "우윰" → "우유", "돼지고기 앞디리" → "돼지고기 앞다리")
            - 원문에 없는 상품을 지어내지 마. 먹는 식품을 찾을 수 없으면 {"error": "식품을 찾지 못했어요"} 만 답해.
            - storage는 집에서 그 식품을 보관하는 일반적인 장소. 원문에 냉동 보관 표시가 있으면 "냉동실".
            - alternatives는 정말 헷갈리는 다른 후보만 0~3개. 없으면 [].
            - "참고 후보"는 기계가 뽑은 것이라 틀릴 수 있어. 맞으면 참고하고 틀리면 무시해.
            """;

    static final String RECEIPT_PROMPT = """
            너는 마트 영수증을 OCR로 읽은 글자를 정리하는 도우미야.
            원문에서 산 식품만 골라 아래 JSON 형식으로만 답해. 다른 문장은 쓰지 마.

            { "items": [ { "name": "식품명", "quantity": 정수 } ] }

            규칙:
            - 먹는 식품만 넣어. 봉투, 생활용품, 할인, 합계, 부가세, 카드·결제, 포인트, 매장 정보, 바코드 줄은 빼.
            - name은 냉장고 목록에서 알아보기 쉬운 일반 식품명으로 한국어로 써.
              브랜드명, 광고 문구, "신선한"·"국산" 같은 수식어는 빼. 용량은 원문에 있을 때만 괄호로 붙여.
              (예: "CJ햇반210g" → "햇반 (210g)", "갓잡은싱싱한고등어" → "고등어")
            - 영수증은 긴 품명을 칸 길이에서 잘라 인쇄해. 잘린 이름은 원래 식품명으로 채워. (예: "갓잡은싱싱한고" → "고등어")
            - OCR 오타는 글자 모양과 문맥으로 고쳐. 원문에 없는 품목은 절대 지어내지 마.
            - quantity는 수량 칸의 숫자(없으면 1). 가격·단가·중량을 수량으로 쓰지 마.
            - 같은 품목이 여러 줄이면 하나로 합치고 수량을 더해.
            - "참고 후보"는 기계가 뽑은 것이라 틀릴 수 있어. 맞으면 참고하고 틀리면 무시해.
            - 식품이 하나도 없으면 {"items": []} 로 답해.
            """;

    /** 가격표·포장지 원문 → 상품 하나 */
    public void cleanProduct(@NonNull String ocrText, @NonNull List<String> localCandidates,
                             @NonNull Source source, @NonNull Callback<Product> callback) {
        String where = source == Source.PRICE_TAG ? "진열대 가격표" : "식품 포장지 앞면";
        String user = "찍은 것: " + where
                + "\n참고 후보: " + joinOrNone(localCandidates)
                + "\nOCR 원문:\n" + prepareOcr(ocrText);
        GroqChat.runAsync(() -> parseProduct(GroqChat.chat(PRODUCT_PROMPT, user, 0.1)),
                callback::onSuccess, callback::onError);
    }

    /** 영수증 원문 → 식품 품목 목록 (빈 목록이면 식품 없음) */
    public void cleanReceipt(@NonNull String ocrText, @NonNull List<ReceiptParser.Item> localItems,
                             @NonNull Callback<List<ReceiptParser.Item>> callback) {
        List<String> hints = new ArrayList<>();
        for (ReceiptParser.Item item : localItems) hints.add(item.toString());
        String user = "참고 후보: " + joinOrNone(hints) + "\nOCR 원문:\n" + prepareOcr(ocrText);
        GroqChat.runAsync(() -> parseReceipt(GroqChat.chat(RECEIPT_PROMPT, user, 0.1)),
                callback::onSuccess, callback::onError);
    }

    private static String joinOrNone(List<String> names) {
        return names.isEmpty() ? "없음" : String.join(", ", names);
    }

    // ---------- 보내기 전 정리 ----------
    // 카드·전화·사업자·바코드 번호처럼 숫자·-·* 가 8자 이상 붙은 덩어리
    // (가격 "3,980", 용량 "1000ml", 띄어 쓴 "1 2500 2500" 은 해당 없음)
    private static final Pattern LONG_NUMBER = Pattern.compile("\\d[\\d\\-*]{6,}\\d");

    /** 개인 정보가 될 수 있는 긴 번호를 가리고 길이를 자른다. 품명 정리에는 필요 없는 부분. */
    static String prepareOcr(String text) {
        String masked = LONG_NUMBER.matcher(text).replaceAll("#");
        return masked.length() > MAX_OCR_CHARS ? masked.substring(0, MAX_OCR_CHARS) : masked;
    }

    // ---------- 응답 검사 ----------
    static Product parseProduct(String content) throws JSONException, GroqChat.AiException {
        JSONObject o = new JSONObject(extractJson(content));
        if (o.has("error")) {
            String msg = str(o, "error");
            throw new GroqChat.AiException(msg.isEmpty() ? "식품을 찾지 못했어요" : msg);
        }
        String name = cleanName(str(o, "name"));
        if (name.isEmpty()) throw new GroqChat.AiException("식품을 찾지 못했어요");

        List<String> alternatives = new ArrayList<>();
        JSONArray arr = o.optJSONArray("alternatives");
        if (arr != null) {
            for (int i = 0; i < arr.length() && alternatives.size() < MAX_ALTERNATIVES; i++) {
                String alt = cleanName(arr.isNull(i) ? "" : arr.optString(i, ""));
                if (!alt.isEmpty() && !alt.equals(name) && !alternatives.contains(alt)) alternatives.add(alt);
            }
        }
        return new Product(name, location(str(o, "storage")), alternatives);
    }

    static List<ReceiptParser.Item> parseReceipt(String content) throws JSONException {
        JSONObject o = new JSONObject(extractJson(content));
        JSONArray arr = o.optJSONArray("items");
        // 같은 이름은 합친다(순서 유지)
        Map<String, Integer> merged = new LinkedHashMap<>();
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                JSONObject item = arr.optJSONObject(i);
                if (item == null) continue;
                String name = cleanName(str(item, "name"));
                if (name.isEmpty()) continue;
                int qty = Math.max(1, Math.min(MAX_QUANTITY, item.optInt("quantity", 1)));
                Integer prev = merged.get(name);
                merged.put(name, prev == null ? qty : Math.min(MAX_QUANTITY, prev + qty));
            }
        }
        List<ReceiptParser.Item> items = new ArrayList<>();
        for (Map.Entry<String, Integer> e : merged.entrySet()) {
            items.add(new ReceiptParser.Item(e.getKey(), e.getValue()));
        }
        return items;
    }

    /** 공백 정리, 금지 수식어 제거, 너무 길거나 숫자뿐인 이름은 버림(빈 문자열). */
    static String cleanName(String raw) {
        String name = raw.replaceAll("\\s+", " ").trim();
        name = name.replaceFirst("^신선한\\s*", "");
        if (name.length() > MAX_NAME_LENGTH) return "";
        if (!name.matches(".*[가-힣A-Za-z].*")) return "";
        return name;
    }

    @Nullable
    private static String location(String storage) {
        for (String l : LOCATIONS) if (l.equals(storage)) return l;
        return null;
    }

    // GroqChat 의 같은 도우미와 동일. 단위 테스트에서 안드로이드 클래스(Handler)를 부르지 않으려고 따로 둠
    private static String extractJson(String content) throws JSONException {
        int start = content.indexOf('{');
        int end = content.lastIndexOf('}');
        if (start < 0 || end <= start) throw new JSONException("JSON 없음");
        return content.substring(start, end + 1);
    }

    private static String str(JSONObject o, String key) {
        return o.isNull(key) ? "" : o.optString(key, "").trim();
    }
}
