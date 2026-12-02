package com.wms.graph;

import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.stream.Collectors;
import static org.junit.jupiter.api.Assertions.*;

class KnowledgeExtractorTest {
    private final KnowledgeExtractor extractor = new KnowledgeExtractor();
    @Test void longestMatchDoesNotInventNestedEntities() {
        assertEquals(List.of("入库单"), extractor.detectNames("入库单"));
    }
    @Test void predicateBelongsToItsOwnEntityPair() {
        GraphData data = extractor.extract("库管员负责入库并审核入库单。质检员属于质检部。", 100);
        assertTrue(has(data, "库管员", "负责", "入库"));
        assertTrue(has(data, "库管员", "审核", "入库单"));
        assertTrue(has(data, "质检员", "属于", "质检部"));
        assertFalse(has(data, "入库", "审核", "入库单"));
    }
    @Test void passiveVoiceReversesDirection() {
        assertTrue(has(extractor.extract("入库单由库管员审核", 100), "库管员", "审核", "入库单"));
    }
    @Test void prohibitionsAndOptionalRulesAreNotPositiveFacts() {
        GraphData graph = extractor.extract("库管员不得审批出库单。质检员无需审核领料单。", 100);
        assertTrue(has(graph, "库管员", "不得审批", "出库单"));
        assertTrue(has(graph, "质检员", "无需审核", "领料单"));
        assertFalse(has(graph, "库管员", "审批", "出库单"));
        assertTrue(has(extractor.extract("库管员不属于质检部", 100), "库管员", "不属于", "质检部"));
    }
    @Test void cooccurrenceIsExplicitlyMarked() {
        assertTrue(has(extractor.extract("电压表和入库单", 100), "电压表", "共现", "入库单"));
    }
    @Test void codesDoNotCreatePrefixSystemsOrPlaceholderEntities() {
        List<String> names = extractor.detectNames("TR-02、SUP-118、WMS-QC-021、A-XX-YY-ZZ、2026-10-31");
        assertTrue(names.containsAll(List.of("TR-02", "SUP-118", "WMS-QC-021")));
        assertFalse(names.contains("WMS")); assertFalse(names.contains("A-XX-YY-ZZ"));
        assertFalse(names.contains("2026-10-31"));
    }
    @Test void longClauseTailIsProcessedAndEntityCapIsDisclosed() {
        GraphData data = extractor.extract("说明".repeat(500) + "库管员负责入库单", 100);
        assertTrue(has(data, "库管员", "负责", "入库单"));
        GraphData limited = extractor.extract("库管员负责入库单。质检员属于质检部。", 1);
        assertEquals(1, limited.getEntities().size()); assertTrue(limited.isTruncated());
        assertTrue(limited.getRelations().isEmpty());
    }
    private boolean has(GraphData data, String source, String type, String target) {
        return data.getRelations().stream().anyMatch(r -> r.getSource().equals(source)
                && r.getType().equals(type) && r.getTarget().equals(target));
    }
}
