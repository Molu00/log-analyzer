package io.github.molu00.loganalyzer.cases;

/** 已結案的案件不能直接修改，必須先重新開啟並說明原因。 */
public class CaseClosedException extends RuntimeException {
    public CaseClosedException(String id) {
        super("案件 " + id + " 已結案，不能直接修改");
    }
}
