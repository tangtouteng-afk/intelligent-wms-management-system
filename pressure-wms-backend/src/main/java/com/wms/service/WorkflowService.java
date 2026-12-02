package com.wms.service;

import com.wms.rag.ChatModel;
import com.wms.rag.EmbeddingEngine;
import com.wms.rag.RagProperties;
import com.wms.rag.VectorStore;
import com.wms.workflow.DifyWorkflowClient;
import com.wms.workflow.WorkflowProperties;
import com.wms.workflow.WorkflowTrace;
import com.wms.workflow.WorkflowRetrieval;
import static com.wms.workflow.WorkflowDefinition.*;
import lombok.extern.log4j.Log4j2;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 阶段2 加分项：工作流 / 编排引擎。
 *
 * <p>DAG：输入校验 → 意图识别与条件路由 →〔私有向量检索 ∥ 图谱事实检索〕
 * → 融合重排 → 上下文构建 → 生成（本地 DeepSeek / Dify 工作流）→ 引用校验 → 会话落库。</p>
 *
 * <p>与 {@link ChatService} 的关系：普通问答接口保持不变；本服务把同样的能力
 * 拆成可观测节点，并额外支持智能路由、并行检索分支、Dify 编排与自动降级。
 * 检索仍然强制带 owner_user_id，图谱查询仍然带 owner 隔离。</p>
 */
@Log4j2
@Service
public class WorkflowService {

    private static final Pattern CITATION = Pattern.compile("\\[(\\d+)\\]");
    private static final List<String> DOMAIN_TERMS = Arrays.asList(
            "电压表", "入库", "出库", "盘点", "验收", "抽检", "质检", "上架", "安全库存",
            "补货", "采购单", "送货单", "入库单", "出库单", "供应商", "库管员", "质检员",
            "复核员", "拣货员", "仓储经理", "仓储部", "采购员", "A区", "退货");

    private final WorkflowRetrieval retrieval;
    private final EmbeddingEngine embeddingEngine;
    private final ChatModel chatModel;
    private final GraphService graphService;
    private final ChatHistoryService historyService;
    private final RagProperties ragProps;
    private final WorkflowProperties props;
    private final DifyWorkflowClient dify;

    public WorkflowService(VectorStore vectorStore, EmbeddingEngine embeddingEngine, ChatModel chatModel,
                           GraphService graphService, ChatHistoryService historyService, RagProperties ragProps,
                           WorkflowProperties props, DifyWorkflowClient dify) {
        this.embeddingEngine = embeddingEngine;
        this.chatModel = chatModel;
        this.graphService = graphService;
        this.historyService = historyService;
        this.ragProps = ragProps;
        this.props = props;
        this.dify = dify;
        this.retrieval = new WorkflowRetrieval(vectorStore, embeddingEngine, graphService, ragProps);
    }

    /** 供前端绘制 DAG 的节点定义与执行引擎状态 */
    public Map<String, Object> status(Long userId) {
        String engine = decideEngine();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("configuredMode", props.getMode());
        data.put("engine", engine);
        data.put("engineLabel", engineLabel(engine));
        data.put("dify", dify.details());
        data.put("llm", chatModel.details());
        data.put("graph", graphService.status(userId));
        data.put("supportedModes", new String[]{"auto", "rag", "graph", "hybrid"});
        data.put("nodes", nodeDefinitions());
        data.put("edges", edgeDefinitions());
        return data;
    }

    /**
     * 跑一次工作流。返回结构与 /api/rag/chat 兼容，额外带 workflow 执行轨迹。
     *
     * @param mode auto=意图识别自动选路 | rag | graph | hybrid
     */
    public Map<String, Object> run(Long userId, String sessionId, String question, String mode) {
        if (question == null || question.trim().isEmpty()) {
            throw new IllegalArgumentException("问题不能为空");
        }
        String text = question.trim().length() > 2000 ? question.trim().substring(0, 2000) : question.trim();
        String sid = ChatService.normalizeSession(sessionId);
        String requested = normalizeRequested(mode);
        String engine = decideEngine();
        WorkflowTrace trace = startTrace(userId, sid, text, requested, engine);
        WorkflowRetrieval.Result context = retrieval.retrieve(userId, text, trace.getRoute(), trace);
        RankedContext ranked = rank(context.hits(), context.graph(), context.actualMode(), trace);
        Prompts prompts = buildPrompts(text, ranked.hits(), context.graph(), context.actualMode(), trace);
        Generation generation = generate(engine, prompts, text, context.actualMode(), userId, context.degrade(), trace);
        verifyCitations(generation.answer(), ranked.hits().size() + ranked.facts().size(), trace);

        List<Map<String, Object>> sources = ChatService.buildSources(ranked.hits());
        trace.record("persist", "会话与引用落库", "persist", "success", 0,
                "写入 2 条会话消息，引用 " + sources.size() + " 条", null);
        trace.setDegradeNote(context.degrade().toString());
        log.info("工作流完成 userId={}, engine={}, route={}, mode={}, chunks={}, facts={}, cost={}ms",
                userId, engine, trace.getRoute(), context.actualMode(), ranked.hits().size(),
                ranked.facts().size(), elapsed(generation.beginNanos()));
        Map<String, Object> data = responseData(sid, requested, trace, context, ranked, generation.answer(), sources);
        historyService.saveExchange(userId, sid, text, data);
        return data;
    }

    private WorkflowTrace startTrace(Long userId, String sid, String text, String requested, String engine) {
        WorkflowTrace trace = new WorkflowTrace();
        trace.setEngine(engine);
        trace.setEngineLabel(engineLabel(engine));
        trace.setEngineNote("dify".equals(engine)
                ? "检索与隐私隔离留在 WMS，提示词编排与生成交给 Dify 工作流"
                : "全部节点在 Java 进程内执行，未配置 DIFY_API_KEY 时也能完整演示");
        trace.setRequestedMode(requested);

        // ① 输入校验 / 会话准备
        Map<String, Object> startInfo = new LinkedHashMap<>();
        startInfo.put("questionLength", text.length());
        startInfo.put("sessionId", sid);
        startInfo.put("ownerUserId", userId);
        trace.record("start", "输入校验与会话准备", "start", "success", 0,
                "问题 " + text.length() + " 字，会话 " + sid, startInfo);

        // ② 意图识别 + 条件路由（编排的核心分支节点）
        Map<String, Object> intent = recognize(text, requested);
        String route = String.valueOf(intent.get("route"));
        trace.setRoute(route);
        trace.record("intent", "意图识别与条件路由", "condition", "success", 0,
                "路由=" + route + "，命中关键词 " + intent.get("keywords"), intent);

        return trace;
    }

    private RankedContext rank(List<VectorStore.Hit> hits, GraphService.GraphContext graph,
                               String actualMode, WorkflowTrace trace) {
        // ⑤ 融合重排：按相关度排序、截断，图谱事实去重限长
        List<VectorStore.Hit> ranked = new ArrayList<>(hits);
        Collections.sort(ranked, (left, right) -> Double.compare(right.getScore(), left.getScore()));
        int topK = Math.max(1, ragProps.getTopK());
        if (ranked.size() > topK) {
            ranked = new ArrayList<>(ranked.subList(0, topK));
        }
        List<String> facts = dedupeFacts(graph == null ? null : graph.getFacts(), 12);
        if (graph != null && graph.getFacts() != null) {
            graph.setFacts(facts);
        }
        Map<String, Object> rerankDetails = new LinkedHashMap<>();
        rerankDetails.put("keptChunks", ranked.size());
        rerankDetails.put("keptFacts", facts.size());
        rerankDetails.put("actualMode", actualMode);
        trace.record("rerank", "融合重排与去重", "rerank", "success", 0,
                "保留 " + ranked.size() + " 个分块 / " + facts.size() + " 条事实", rerankDetails);

        return new RankedContext(ranked, facts);
    }

    private Prompts buildPrompts(String text, List<VectorStore.Hit> ranked,
                                 GraphService.GraphContext graph, String actualMode, WorkflowTrace trace) {
        // ⑥ 上下文构建
        final String userPrompt = ChatService.buildPrompt(text, ranked, graph, actualMode);
        final String systemPrompt = ChatService.systemPrompt(actualMode);
        Map<String, Object> promptDetails = new LinkedHashMap<>();
        promptDetails.put("promptLength", userPrompt.length());
        promptDetails.put("systemPromptLength", systemPrompt.length());
        trace.record("prompt", "上下文与提示词构建", "prompt", "success", 0,
                "提示词 " + userPrompt.length() + " 字（含 [编号] 引用）", promptDetails);

        return new Prompts(systemPrompt, userPrompt);
    }

    private Generation generate(String engine, Prompts prompts, String text, String actualMode,
                                Long userId, StringBuilder degrade, WorkflowTrace trace) {
        // ⑦ 生成：Dify 工作流或本地 DeepSeek；Dify 失败自动降级，演示不中断
        long llmBegin = System.nanoTime();
        String answer;
        String llmStatus = "success";
        String llmError = null;
        if ("dify".equals(engine)) {
            try {
                answer = dify.generate(prompts.system(), prompts.user(), text, actualMode, userId);
            } catch (RuntimeException e) {
                llmError = e.getMessage() == null ? "Dify 调用失败" : e.getMessage();
                llmStatus = "degraded";
                answer = chatModel.chat(prompts.system(), prompts.user());
                if (degrade.length() > 0) {
                    degrade.append("；");
                }
                degrade.append("Dify 调用失败，已自动降级到本地 DeepSeek 链路");
                log.warn("Dify 工作流调用失败，降级：{}", llmError);
            }
        } else {
            answer = chatModel.chat(prompts.system(), prompts.user());
        }
        if (answer == null) {
            answer = "";
        }
        Map<String, Object> llmDetails = new LinkedHashMap<>();
        llmDetails.put("engine", llmStatus.equals("degraded") ? "deepseek-local-fallback" : engine);
        llmDetails.put("chatMode", chatModel.mode());
        llmDetails.put("answerLength", answer.length());
        if (llmError != null) {
            llmDetails.put("error", llmError);
        }
        trace.record("llm", "大模型生成（可插拔）", "llm", llmStatus, elapsed(llmBegin),
                ("dify".equals(engine) && llmError == null ? "Dify 工作流" : "本地 " + chatModel.mode())
                        + " 生成 " + answer.length() + " 字", llmDetails);

        return new Generation(answer, llmBegin);
    }

    private void verifyCitations(String answer, int validMax, WorkflowTrace trace) {
        // ⑧ 引用校验：回答里出现的 [n] 必须落在本次提供的资料编号范围内
        Set<Integer> cited = new LinkedHashSet<>();
        List<Integer> invalid = new ArrayList<>();
        Matcher matcher = CITATION.matcher(answer);
        while (matcher.find()) {
            try {
                int index = Integer.parseInt(matcher.group(1));
                cited.add(index);
                if (index < 1 || index > validMax) {
                    invalid.add(index);
                }
            } catch (NumberFormatException ignored) {
                // 忽略超大编号
            }
        }
        Map<String, Object> verifyDetails = new LinkedHashMap<>();
        verifyDetails.put("validMax", validMax);
        verifyDetails.put("cited", cited);
        verifyDetails.put("invalid", invalid);
        verifyDetails.put("warning", invalid.isEmpty() ? "" : "回答中存在超出资料范围的引用编号");
        trace.record("verify", "引用校验与后处理", "verify", invalid.isEmpty() ? "success" : "warning", 0,
                cited.size() + " 个引用编号，越界 " + invalid.size() + " 个", verifyDetails);

    }

    private Map<String, Object> responseData(String sid, String requested, WorkflowTrace trace,
            WorkflowRetrieval.Result context, RankedContext ranked, String answer, List<Map<String, Object>> sources) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("sessionId", sid);
        data.put("answer", answer);
        data.put("sources", sources);
        data.put("retrieved", ranked.hits().size());
        data.put("mode", context.actualMode());
        data.put("requestedMode", requested);
        if (!trace.getDegradeNote().isEmpty()) data.put("degradeNote", trace.getDegradeNote());
        data.put("chatMode", chatModel.mode());
        data.put("embeddingMode", embeddingEngine.mode());
        data.put("graph", ChatService.graphPayload(context.graph()));
        data.put("workflow", trace.payload());
        return data;
    }

    private record RankedContext(List<VectorStore.Hit> hits, List<String> facts) { }
    private record Prompts(String system, String user) { }
    private record Generation(String answer, long beginNanos) { }

    /** 条件路由：显式模式优先；auto 时按问题里的关系类词汇决定是否启用图谱 */
    private Map<String, Object> recognize(String question, String requested) {
        List<String> keywords = new ArrayList<>();
        for (String term : DOMAIN_TERMS) {
            if (question.contains(term) && !keywords.contains(term)) {
                keywords.add(term);
            }
        }
        boolean relationIntent = question.contains("关系") || question.contains("关联")
                || question.contains("谁负责") || question.contains("链路")
                || question.contains("图谱") || question.contains("流程")
                || question.contains("涉及");
        String route;
        String reason;
        if (!"auto".equals(requested)) {
            route = requested;
            reason = "用户显式指定 " + requested;
        } else if (relationIntent) {
            route = "hybrid";
            reason = "检测到关系/流程类意图，走向量 + 图谱融合分支";
        } else {
            route = "rag";
            reason = "事实型问题，走向量检索分支";
        }
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("route", route);
        info.put("reason", reason);
        info.put("keywords", keywords);
        info.put("relationIntent", relationIntent);
        return info;
    }

    private static List<String> dedupeFacts(List<String> raw, int limit) {
        List<String> result = new ArrayList<>();
        if (raw == null) {
            return result;
        }
        Set<String> seen = new LinkedHashSet<>();
        for (String fact : raw) {
            if (fact == null || fact.trim().isEmpty()) {
                continue;
            }
            if (seen.add(fact.trim()) && result.size() < limit) {
                result.add(fact.trim());
            }
        }
        return result;
    }

    private String decideEngine() {
        String mode = props.getMode() == null ? "auto" : props.getMode().trim().toLowerCase();
        if ("local".equals(mode)) {
            return "local";
        }
        return dify.configured() ? "dify" : "local";
    }

    private static String engineLabel(String engine) {
        return "dify".equals(engine) ? "Dify 工作流编排" : "本地 DAG 编排";
    }

    private static String normalizeRequested(String mode) {
        if (mode == null || mode.trim().isEmpty()) {
            return "auto";
        }
        String value = mode.trim().toLowerCase();
        if ("graphrag".equals(value) || "graph-rag".equals(value)) {
            return "graph";
        }
        if ("mix".equals(value) || "fusion".equals(value) || "both".equals(value)) {
            return "hybrid";
        }
        if ("workflow".equals(value) || "auto".equals(value) || "rag".equals(value)
                || "graph".equals(value) || "hybrid".equals(value)) {
            return value;
        }
        return "auto";
    }

    private static long elapsed(long beginNanos) {
        return (System.nanoTime() - beginNanos) / 1_000_000L;
    }

}
