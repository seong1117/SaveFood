package com.savefood.app.ui.scan;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import com.savefood.app.data.GroqChat;

import org.junit.Test;

import java.util.List;

public class ScanAiClientTest {

    @Test
    public void product_basic() throws Exception {
        ScanAiClient.Product p = ScanAiClient.parseProduct(
                "{\"name\":\"우유 (1L)\",\"storage\":\"냉장실\",\"alternatives\":[\"우유 (1L)\",\"두유 (1L)\"]}");
        assertEquals("우유 (1L)", p.name);
        assertEquals("냉장실", p.location);
        // 이름과 같은 후보는 뺀다
        assertEquals(List.of("두유 (1L)"), p.alternatives);
    }

    @Test
    public void product_textAroundJson_andUnknownStorage() throws Exception {
        ScanAiClient.Product p = ScanAiClient.parseProduct(
                "결과: {\"name\":\"  깐마늘   (200g) \",\"storage\":\"냉장고\"} 끝");
        assertEquals("깐마늘 (200g)", p.name);
        assertNull(p.location);
        assertTrue(p.alternatives.isEmpty());
    }

    @Test
    public void product_dropsModifier() throws Exception {
        assertEquals("연어 필렛 (200g)",
                ScanAiClient.parseProduct("{\"name\":\"신선한 연어 필렛 (200g)\"}").name);
    }

    @Test
    public void product_error() throws Exception {
        try {
            ScanAiClient.parseProduct("{\"error\":\"식품을 찾지 못했어요\"}");
            fail();
        } catch (GroqChat.AiException e) {
            assertEquals("식품을 찾지 못했어요", e.getMessage());
        }
    }

    @Test(expected = GroqChat.AiException.class)
    public void product_numbersOnlyName() throws Exception {
        ScanAiClient.parseProduct("{\"name\":\"3,980\"}");
    }

    @Test
    public void receipt_mergesAndClamps() throws Exception {
        List<ReceiptParser.Item> items = ScanAiClient.parseReceipt("{\"items\":["
                + "{\"name\":\"고등어\",\"quantity\":1},"
                + "{\"name\":\"두부\",\"quantity\":0},"
                + "{\"name\":\"고등어\",\"quantity\":2},"
                + "{\"name\":\"\",\"quantity\":3},"
                + "{\"name\":\"계란 (30구)\",\"quantity\":500}]}");
        assertEquals(3, items.size());
        assertEquals("고등어", items.get(0).name);
        assertEquals(3, items.get(0).quantity);
        assertEquals(1, items.get(1).quantity);
        assertEquals(ScanAiClient.MAX_QUANTITY, items.get(2).quantity);
    }

    @Test
    public void receipt_empty() throws Exception {
        assertTrue(ScanAiClient.parseReceipt("{\"items\":[]}").isEmpty());
        assertTrue(ScanAiClient.parseReceipt("{}").isEmpty());
    }

    @Test
    public void prepareOcr_masksLongNumbers() {
        String out = ScanAiClient.prepareOcr("카드 1234-56**-****-7890\n바코드 8801234567890\n우유 1000ml 1 2500 2,500");
        assertFalse(out.contains("1234"));
        assertFalse(out.contains("8801234567890"));
        assertTrue(out.contains("우유 1000ml 1 2500 2,500"));
    }

    @Test
    public void prepareOcr_truncates() {
        assertEquals(ScanAiClient.MAX_OCR_CHARS, ScanAiClient.prepareOcr("가".repeat(5000)).length());
    }
}
