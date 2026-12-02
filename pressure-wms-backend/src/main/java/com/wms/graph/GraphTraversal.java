package com.wms.graph;

import lombok.Data;
import java.util.*;
import java.util.stream.Collectors;

/** 纯内存有界投影：BFS 距离、节点/边上限以及可回溯的明确事实。 */
public final class GraphTraversal {
    private GraphTraversal() { }

    public static Projection project(GraphStore.Snapshot snapshot, String query, boolean question,
                                     int depth, int nodeLimit, int edgeLimit, int factLimit) {
        Projection result = new Projection();
        Map<String, GraphStore.EntityRow> entities = snapshot.getEntities().stream()
                .collect(Collectors.toMap(GraphStore.EntityRow::getId, e -> e, (a, b) -> a, LinkedHashMap::new));
        Map<String, List<GraphStore.RelRow>> adjacency = new HashMap<>();
        for (GraphStore.RelRow relation : snapshot.getRelations()) {
            if (!entities.containsKey(relation.getSource()) || !entities.containsKey(relation.getTarget())) continue;
            adjacency.computeIfAbsent(relation.getSource(), k -> new ArrayList<>()).add(relation);
            adjacency.computeIfAbsent(relation.getTarget(), k -> new ArrayList<>()).add(relation);
        }
        String text = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        List<String> seeds = entities.values().stream().filter(e -> !text.isEmpty() && (question
                        ? text.contains(e.getName().toLowerCase(Locale.ROOT))
                        : e.getName().toLowerCase(Locale.ROOT).contains(text)))
                .sorted(Comparator.comparingInt((GraphStore.EntityRow e) -> e.getName().length()).reversed()
                        .thenComparing(GraphStore.EntityRow::getId))
                .map(GraphStore.EntityRow::getId).collect(Collectors.toList());
        if (!question && seeds.isEmpty() && !text.isEmpty()) {
            for (GraphStore.MentionRow m : snapshot.getMentions()) {
                if (m.getFilename().toLowerCase(Locale.ROOT).contains(text) && entities.containsKey(m.getEntityId())
                        && !seeds.contains(m.getEntityId())) seeds.add(m.getEntityId());
            }
        }
        if (!question && text.isEmpty()) {
            seeds = entities.keySet().stream().sorted(Comparator
                    .comparingInt((String id) -> adjacency.getOrDefault(id, List.of()).size()).reversed()
                    .thenComparing(id -> id)).collect(Collectors.toList());
        }
        int cap = Math.max(1, nodeLimit), edges = Math.max(1, edgeLimit);
        Map<String, Integer> distance = new LinkedHashMap<>();
        ArrayDeque<String> frontier = new ArrayDeque<>();
        int seedCap = text.isEmpty() ? Math.min(cap, Math.max(1, cap / 4)) : cap;
        for (String seed : seeds) {
            if (distance.size() == seedCap) { result.truncated = true; break; }
            distance.put(seed, 0); frontier.add(seed);
            result.seeds.add(entities.get(seed).getName());
        }
        while (!frontier.isEmpty()) {
            String current = frontier.removeFirst();
            int hop = distance.get(current);
            if (hop >= depth) continue;
            for (GraphStore.RelRow relation : adjacency.getOrDefault(current, List.of())) {
                String next = relation.getSource().equals(current) ? relation.getTarget() : relation.getSource();
                if (distance.containsKey(next)) continue;
                if (distance.size() >= cap) { result.truncated = true; continue; }
                distance.put(next, hop + 1); frontier.addLast(next);
            }
        }
        for (Map.Entry<String, Integer> entry : distance.entrySet()) {
            GraphStore.EntityRow entity = entities.get(entry.getKey());
            result.nodes.add(new LinkedHashMap<>(Map.of("id", entity.getId(), "name", entity.getName(),
                    "type", entity.getType(), "hop", entry.getValue(), "degree", 0)));
        }
        List<GraphStore.RelRow> selected = snapshot.getRelations().stream()
                .filter(r -> distance.containsKey(r.getSource()) && distance.containsKey(r.getTarget()))
                .sorted(Comparator.comparingInt((GraphStore.RelRow r) ->
                                distance.get(r.getSource()) + distance.get(r.getTarget()))
                        .thenComparing(Comparator.comparingInt(GraphStore.RelRow::getWeight).reversed())
                        .thenComparing(GraphStore.RelRow::getSource).thenComparing(GraphStore.RelRow::getType))
                .collect(Collectors.toList());
        Map<String, String> filenames = snapshot.docNames();
        for (GraphStore.RelRow relation : selected) {
            if (result.links.size() >= edges) { result.truncated = true; break; }
            Map<String, Object> link = new LinkedHashMap<>();
            link.put("id", "fact:" + relation.getDocId() + ":" + relation.getSource() + ":"
                    + relation.getType() + ":" + relation.getTarget());
            link.put("source", relation.getSource()); link.put("target", relation.getTarget());
            link.put("type", relation.getType()); link.put("weight", relation.getWeight());
            link.put("docId", relation.getDocId()); link.put("evidence", relation.getEvidence());
            link.put("filename", filenames.getOrDefault(String.valueOf(relation.getDocId()), "未知来源"));
            result.links.add(link);
            if (!"共现".equals(relation.getType()) && relation.getEvidence() != null
                    && !relation.getEvidence().isBlank() && result.evidence.size() < Math.max(1, factLimit)) {
                Map<String, Object> evidence = new LinkedHashMap<>(link);
                evidence.put("subject", entities.get(relation.getSource()).getName());
                evidence.put("object", entities.get(relation.getTarget()).getName());
                result.evidence.add(evidence);
                result.facts.add(evidence.get("subject") + " —[" + relation.getType() + "]→ " + evidence.get("object")
                        + "，来源《" + evidence.get("filename") + "》，原文：" + relation.getEvidence());
            }
        }
        Set<String> docNodes = new HashSet<>();
        for (GraphStore.MentionRow mention : snapshot.getMentions()) {
            if (!distance.containsKey(mention.getEntityId())) continue;
            String docId = "doc:" + mention.getDocId();
            if (!docNodes.contains(docId)) {
                if (result.nodes.size() >= cap) { result.truncated = true; continue; }
                docNodes.add(docId);
                result.nodes.add(new LinkedHashMap<>(Map.of("id", docId, "name", mention.getFilename(),
                        "type", "文档", "docId", mention.getDocId(), "degree", 0)));
            }
            if (result.links.size() >= edges) { result.truncated = true; continue; }
            result.links.add(new LinkedHashMap<>(Map.of("id", "mention:" + docId + ":" + mention.getEntityId(), "source", docId,
                    "target", mention.getEntityId(), "type", "提及", "weight", 1, "docId", mention.getDocId(),
                    "filename", mention.getFilename(), "evidence", "")));
        }
        Map<String, Integer> degrees = new HashMap<>();
        for (Map<String, Object> link : result.links) {
            degrees.merge((String) link.get("source"), 1, Integer::sum);
            degrees.merge((String) link.get("target"), 1, Integer::sum);
        }
        for (Map<String, Object> node : result.nodes) node.put("degree", degrees.getOrDefault(node.get("id"), 0));
        result.truncated |= snapshot.isTruncated();
        return result;
    }

    @Data
    public static class Projection {
        private final List<Map<String, Object>> nodes = new ArrayList<>();
        private final List<Map<String, Object>> links = new ArrayList<>();
        private final List<Map<String, Object>> evidence = new ArrayList<>();
        private final List<String> facts = new ArrayList<>();
        private final List<String> seeds = new ArrayList<>();
        private boolean truncated;
        public Map<String, Object> view() {
            return Map.of("nodes", nodes, "links", links, "seeds", seeds, "truncated", truncated);
        }
    }
}
