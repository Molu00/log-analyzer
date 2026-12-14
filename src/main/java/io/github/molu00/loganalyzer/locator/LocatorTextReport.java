package io.github.molu00.loganalyzer.locator;

import java.io.PrintStream;

/** 把錯誤定位結果印成純文字，給在伺服器上直接執行時使用。 */
public class LocatorTextReport {

    private final PrintStream out;

    public LocatorTextReport(PrintStream out) {
        this.out = out;
    }

    public void print(LocatorResult result) {
        out.printf("==================== Log 錯誤定位：%s ====================%n", result.format().label());
        out.printf("共 %,d 行，找到 %d 次錯誤，合併後 %d 種%n",
                result.totalLines(), result.findings().size(), result.groups().size());
        int no = 1;
        for (ErrorGroup g : result.groups()) {
            out.println();
            out.printf("■ %d. %s（%d 次）%n", no++, g.type(), g.count());
            out.printf("  訊息：%s%n", g.message());
            if (!g.location().isEmpty()) {
                out.printf("  位置：%s%n", g.location());
            }
            if (g.first().causeChain().size() > 1) {
                out.printf("  例外鏈：%s%n", String.join(" → ", g.first().causeChain()));
            }
            out.printf("  第一次：%s　最後一次：%s%n", g.first().displayTime(), g.last().displayTime());
            out.printf("  出現在第 %s 行%n", g.lineNumbers());
            for (ExcerptLine line : result.excerpt(g.first())) {
                String marker = switch (line.kind()) {
                    case ERROR, ROOT_CAUSE, CAUSED_BY -> ">>";
                    case OWN_KEY -> "★ ";
                    case OWN_CODE -> " *";
                    default -> "  ";
                };
                String number = line.number() == 0 ? "" : String.valueOf(line.number());
                String label = line.kind().label().isEmpty() ? "" : "  ← " + line.kind().label();
                out.printf("  %s %6s | %s%s%n", marker, number, line.text().replace("\t", "    "), label);
            }
        }
        out.println();
    }
}
