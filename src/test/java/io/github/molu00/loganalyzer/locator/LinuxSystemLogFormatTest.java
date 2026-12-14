package io.github.molu00.loganalyzer.locator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class LinuxSystemLogFormatTest {

    private final LinuxSystemLogFormat format = new LinuxSystemLogFormat();

    @ParameterizedTest(name = "{1} ← {0}")
    @CsvSource(delimiter = '|', value = {
            "Out of memory: Killed process 7781 (java) total-vm:8123456kB                    | 記憶體不足（OOM）",
            "report-batch.service: A process of this unit has been killed by the OOM killer. | 記憶體不足（OOM）",
            "quote-agent[3021]: segfault at 0 ip 000055d1c2a3b4c5 sp 00007ffd5e6f7a80 error 4 | 程式異常終止",
            "Failed to start quote-cache.service - Quote Cache Service.                       | 服務啟動失敗／異常結束",
            "quote-cache.service: Main process exited, code=exited, status=1/FAILURE           | 服務啟動失敗／異常結束",
            "write /data/settlement/20261210.csv failed: No space left on device              | 磁碟空間不足",
            "blk_update_request: I/O error, dev sdb, sector 1953124                           | 磁碟 I/O 錯誤",
            "Failed password for root from 192.0.2.45 port 52144 ssh2                         | 登入失敗",
            "connect() failed (111: Connection refused) while connecting to upstream          | 連線失敗",
            "level=error msg=\"pull access denied\"                                            | 其他錯誤",
            "Error: unable to bind 0.0.0.0:6380: address already in use                       | 其他錯誤",
    })
    void 依規則分類(String message, String type) {
        assertEquals(type, LinuxSystemLogFormat.classify(message.strip()));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "backup finished: 152 files copied, 0 errors",
            "rotating log /var/log/trade/error.log, log does not need rotating",
            "sysstat-collect.service: Main process exited, code=exited, status=0/SUCCESS",
            "time=\"2026-12-10T09:30:12+08:00\" level=info msg=\"Container started\"",
            "Started trade-service.service - Trade Service.",
            "oom_reaper: reaped process 7781 (java), now anon-rss:0kB",
            "UDMA_CRC_Error_Count changed from 100 to 100",
    })
    void 正常訊息不算錯誤(String message) {
        assertNull(LinuxSystemLogFormat.classify(message));
    }

    @Test
    void 解析主機程式與時間_並去掉kernel開機秒數() {
        Finding f = format.scan(List.of(
                "Dec 10 03:20:41 app-server-01 kernel: [583214.112901] Out of memory: Killed process 7781 (java)"),
                ScanOptions.NONE).getFirst();
        assertEquals("Dec 10 03:20:41", f.time());
        assertEquals("app-server-01 · kernel", f.location());
        assertEquals("Out of memory: Killed process 7781 (java)", f.message());
        assertEquals(LineKind.ERROR, f.markAt(1));
    }

    @Test
    void journalctl的ISO時間格式也支援() {
        Finding f = format.scan(List.of(
                "2026-12-10T14:00:03+0800 app-server-01 settlement[33410]: write failed: No space left on device"),
                ScanOptions.NONE).getFirst();
        assertEquals("2026-12-10T14:00:03+0800", f.time());
        assertEquals("磁碟空間不足", f.type());
    }

    @Test
    void IP_連接埠_路徑不同的同一種錯誤會合併() throws Exception {
        List<String> lines = LogText.lines(Files.readString(Path.of("sample-data/locator/linux-sample.log")));
        List<ErrorGroup> groups = ErrorLocator.group(format.scan(lines, ScanOptions.NONE));
        ErrorGroup ssh = groups.getFirst();
        assertEquals("登入失敗", ssh.type());
        assertEquals(List.of(4, 5, 7, 8), ssh.lineNumbers());
        Map<String, Integer> countByType = groups.stream()
                .collect(Collectors.groupingBy(ErrorGroup::type, Collectors.summingInt(ErrorGroup::count)));
        assertEquals(3, countByType.get("連線失敗"));
        assertEquals(2, countByType.get("磁碟空間不足"));
        assertEquals(2, countByType.get("記憶體不足（OOM）"));
        assertEquals(23, groups.stream().mapToInt(ErrorGroup::count).sum());
    }
}
