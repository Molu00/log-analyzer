package io.github.molu00.loganalyzer.locator;

import java.util.List;

/** 相同的錯誤合併成一組，統計次數與第一次、最後一次出現的時間。 */
public record ErrorGroup(List<Finding> findings) {

    public ErrorGroup {
        if (findings.isEmpty()) {
            throw new IllegalArgumentException("findings 不可為空");
        }
        findings = List.copyOf(findings);
    }

    public Finding first() {
        return findings.getFirst();
    }

    public Finding last() {
        return findings.getLast();
    }

    public int count() {
        return findings.size();
    }

    public String type() {
        return first().type();
    }

    public String message() {
        return first().message();
    }

    public String location() {
        return first().location();
    }

    public List<Integer> lineNumbers() {
        return findings.stream().map(Finding::startLine).toList();
    }

    /** 畫面上顯示的行號；出現很多次時只列前幾個，避免頁面過長。 */
    public String lineNumbersText(int max) {
        String shown = String.join(", ", findings.stream().limit(max).map(f -> String.valueOf(f.startLine())).toList());
        return count() <= max ? shown : shown + " … 共 " + count() + " 處";
    }
}
