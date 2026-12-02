package com.wms.workflow;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 前端工作流图使用的静态节点与连线。 */
public final class WorkflowDefinition {
    private WorkflowDefinition() { }

    public static List<Map<String, Object>> nodeDefinitions() {
        List<Map<String, Object>> nodes = new ArrayList<>();
        nodes.add(node("start", "输入校验与会话准备", "start", "清洗问题、生成/复用会话 ID、绑定当前用户"));
        nodes.add(node("intent", "意图识别与条件路由", "condition", "抽取业务关键词，按关系类意图自动选择 rag / graph / hybrid"));
        nodes.add(node("vector", "私有向量检索", "retrieval", "bge-small-zh 向量化后仅在当前 owner_user_id 的分块里召回"));
        nodes.add(node("graph", "图谱事实检索", "graph", "以关键词为种子在 Neo4j 里做带 owner 隔离的子图扩展"));
        nodes.add(node("rerank", "融合重排与去重", "rerank", "按相关度排序、截断 topK、图谱事实去重限长"));
        nodes.add(node("prompt", "上下文与提示词构建", "prompt", "拼接带 [编号] 的资料、图谱事实与隐私边界要求"));
        nodes.add(node("llm", "大模型生成（可插拔）", "llm", "本地 DeepSeek 或 Dify 工作流，失败自动降级"));
        nodes.add(node("verify", "引用校验与后处理", "verify", "检查回答里的 [n] 是否落在本次资料编号范围内"));
        nodes.add(node("persist", "会话与引用落库", "persist", "写入 rag_chat_message，问答页历史可见"));
        return nodes;
    }

    private static Map<String, Object> node(String id, String name, String type, String desc) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", id);
        item.put("name", name);
        item.put("type", type);
        item.put("desc", desc);
        return item;
    }

    public static List<Map<String, Object>> edgeDefinitions() {
        List<Map<String, Object>> edges = new ArrayList<>();
        edges.add(edge("start", "intent", ""));
        edges.add(edge("intent", "vector", "非纯图谱"));
        edges.add(edge("intent", "graph", "非纯向量"));
        edges.add(edge("vector", "rerank", ""));
        edges.add(edge("graph", "rerank", ""));
        edges.add(edge("rerank", "prompt", ""));
        edges.add(edge("prompt", "llm", ""));
        edges.add(edge("llm", "verify", ""));
        edges.add(edge("verify", "persist", ""));
        return edges;
    }

    private static Map<String, Object> edge(String from, String to, String label) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("from", from);
        item.put("to", to);
        item.put("label", label);
        return item;
    }
}
