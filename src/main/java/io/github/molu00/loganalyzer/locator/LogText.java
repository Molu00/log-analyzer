package io.github.molu00.loganalyzer.locator;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 把上傳的檔案轉成文字。
 *
 * Linux 上的 log 幾乎都是 UTF-8；但 Windows Server 匯出的檔案常是 UTF-16（PowerShell 預設）
 * 或 Big5（MS950），直接當 UTF-8 讀會變亂碼，所以依序判斷：
 *   1. 檔案開頭有 BOM 標記 → 依標記決定（UTF-8／UTF-16）
 *   2. 是合法的 UTF-8 → UTF-8
 *   3. 否則當成 MS950（繁體中文 Windows 的預設編碼）
 */
public final class LogText {

    private static final Pattern LINE_BREAK = Pattern.compile("\\r\\n|\\r|\\n");

    private LogText() {
    }

    public static String decode(byte[] bytes) {
        if (startsWith(bytes, 0xEF, 0xBB, 0xBF)) {
            return new String(bytes, 3, bytes.length - 3, StandardCharsets.UTF_8);
        }
        if (startsWith(bytes, 0xFF, 0xFE)) {
            return new String(bytes, 2, bytes.length - 2, StandardCharsets.UTF_16LE);
        }
        if (startsWith(bytes, 0xFE, 0xFF)) {
            return new String(bytes, 2, bytes.length - 2, StandardCharsets.UTF_16BE);
        }
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes))
                    .toString();
        } catch (CharacterCodingException notUtf8) {
            Charset big5 = Charset.isSupported("MS950") ? Charset.forName("MS950") : StandardCharsets.ISO_8859_1;
            return new String(bytes, big5);
        }
    }

    /** 切成一行一行；Windows（\r\n）與 Linux（\n）的換行都支援，最後的空行會去掉。 */
    public static List<String> lines(String text) {
        if (text.isEmpty()) {
            return List.of();
        }
        List<String> lines = Arrays.asList(LINE_BREAK.split(text, -1));
        int end = lines.size();
        while (end > 0 && lines.get(end - 1).isEmpty()) {
            end--;
        }
        return List.copyOf(lines.subList(0, end));
    }

    private static boolean startsWith(byte[] bytes, int... prefix) {
        if (bytes.length < prefix.length) {
            return false;
        }
        for (int i = 0; i < prefix.length; i++) {
            if ((bytes[i] & 0xFF) != prefix[i]) {
                return false;
            }
        }
        return true;
    }
}
