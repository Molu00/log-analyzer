package io.github.molu00.loganalyzer.locator;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayOutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

class LogTextTest {

    @Test
    void UTF8() {
        assertEquals("錯誤 error", LogText.decode("錯誤 error".getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void UTF8_開頭有BOM() {
        byte[] body = "錯誤".getBytes(StandardCharsets.UTF_8);
        byte[] bytes = new byte[body.length + 3];
        bytes[0] = (byte) 0xEF;
        bytes[1] = (byte) 0xBB;
        bytes[2] = (byte) 0xBF;
        System.arraycopy(body, 0, bytes, 3, body.length);
        assertEquals("錯誤", LogText.decode(bytes));
    }

    @Test
    void Windows_PowerShell匯出的UTF16() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(0xFF);
        out.write(0xFE);
        out.writeBytes("服務啟動失敗".getBytes(StandardCharsets.UTF_16LE));
        assertEquals("服務啟動失敗", LogText.decode(out.toByteArray()));
    }

    @Test
    void 繁體中文Windows的Big5() {
        assertEquals("磁碟空間不足", LogText.decode("磁碟空間不足".getBytes(Charset.forName("MS950"))));
    }

    @Test
    void 切行時支援各種換行_去掉最後的空行() {
        assertEquals(List.of("a", "", "b", "c"), LogText.lines("a\r\n\nb\rc\n\n"));
        assertEquals(List.of(), LogText.lines(""));
    }
}
