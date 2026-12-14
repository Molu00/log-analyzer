package io.github.molu00.loganalyzer.locator;

import java.util.Arrays;
import java.util.List;

/**
 * 分析選項。
 *
 * @param ownPackages 自己程式的套件名稱開頭（例如 com.example）。stack trace 中屬於這些套件的那幾行，
 *                    就是「自己寫的程式」，通常是最該先查的地方。
 */
public record ScanOptions(List<String> ownPackages) {

    public static final ScanOptions NONE = new ScanOptions(List.of());

    public ScanOptions {
        ownPackages = List.copyOf(ownPackages);
    }

    /** 從畫面輸入的文字建立，多個套件可以用逗號、空白或換行隔開。 */
    public static ScanOptions ofPackages(String text) {
        if (text == null || text.isBlank()) {
            return NONE;
        }
        return new ScanOptions(Arrays.stream(text.split("[,，\\s]+"))
                .map(String::strip)
                .filter(s -> !s.isEmpty())
                .toList());
    }

    /** 這個類別（完整名稱）是否屬於自己的程式。 */
    public boolean isOwnClass(String className) {
        return ownPackages.stream().anyMatch(p -> className.equals(p) || className.startsWith(p.endsWith(".") ? p : p + "."));
    }
}
