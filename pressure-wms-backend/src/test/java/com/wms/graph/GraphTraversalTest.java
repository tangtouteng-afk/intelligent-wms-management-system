package com.wms.graph;

import org.junit.jupiter.api.Test;
import java.util.*;
import java.util.stream.Collectors;
import static org.junit.jupiter.api.Assertions.*;

public class GraphTraversalTest {
    @Test void multiHopEvidencePreservesDirectionAndSource() {
        GraphStore.Snapshot snapshot = sample();
        GraphTraversal.Projection view = GraphTraversal.project(snapshot, "库管员负责什么", true, 2, 20, 20, 10);
        assertEquals(2, view.getEvidence().size());
        assertEquals("库管员", view.getEvidence().get(0).get("subject"));
        assertEquals("规范.txt", view.getEvidence().get(0).get("filename"));
        assertEquals(9L, view.getEvidence().get(0).get("docId"));
        assertTrue(view.getFacts().get(0).contains("原文"));
    }
    @Test void depthOneDoesNotIncludeNextHop() {
        GraphTraversal.Projection view = GraphTraversal.project(sample(), "库管员", true, 1, 20, 20, 10);
        assertEquals(1, view.getEvidence().size());
        assertFalse(view.getNodes().stream().anyMatch(n -> "WMS".equals(n.get("name"))));
    }
    @Test void capIncludesDocumentNodesAndEveryLinkHasBothEndpoints() {
        GraphTraversal.Projection view = GraphTraversal.project(sample(), "库管员", true, 3, 2, 1, 10);
        assertTrue(view.isTruncated()); assertTrue(view.getNodes().size() <= 2); assertTrue(view.getLinks().size() <= 1);
        Set<Object> ids = view.getNodes().stream().map(n -> n.get("id")).collect(Collectors.toSet());
        assertTrue(view.getLinks().stream().allMatch(l -> ids.contains(l.get("source")) && ids.contains(l.get("target"))));
    }
    @Test void cooccurrenceCannotAnswerBusinessQuestions() {
        GraphStore.Snapshot snapshot = sample();
        snapshot.getRelations().forEach(r -> r.setType("共现"));
        assertTrue(GraphTraversal.project(snapshot, "库管员", true, 2, 20, 20, 10).getFacts().isEmpty());
    }
    @Test void filenameSearchAndIsolatedEntityAreBrowsable() {
        GraphStore.Snapshot snapshot = sample(); snapshot.getRelations().clear();
        GraphTraversal.Projection view = GraphTraversal.project(snapshot, "规范", false, 1, 20, 20, 10);
        assertEquals(4, view.getNodes().size()); assertTrue(view.getFacts().isEmpty());
    }
    public static GraphStore.Snapshot sample() {
        GraphStore.Snapshot snapshot = new GraphStore.Snapshot();
        String[] names = { "库管员", "入库单", "WMS" };
        for (int i = 0; i < names.length; i++) {
            GraphStore.EntityRow e = new GraphStore.EntityRow(); e.setId("e" + i); e.setName(names[i]); e.setType("实体");
            snapshot.getEntities().add(e);
            GraphStore.MentionRow m = new GraphStore.MentionRow(); m.setDocId(9L); m.setEntityId(e.getId()); m.setFilename("规范.txt");
            snapshot.getMentions().add(m);
        }
        for (int i = 0; i < 2; i++) {
            GraphStore.RelRow r = new GraphStore.RelRow(); r.setSource("e" + i); r.setTarget("e" + (i + 1));
            r.setType(i == 0 ? "审核" : "使用"); r.setDocId(9L); r.setWeight(1); r.setEvidence("原文依据" + i);
            snapshot.getRelations().add(r);
        }
        return snapshot;
    }
}
