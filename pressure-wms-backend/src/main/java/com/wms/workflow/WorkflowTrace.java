package com.wms.workflow;

import lombok.Data;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * 工作流执行轨迹：每个 DAG 节点记录状态、耗时与摘要，供前端做编排可视化。
 *
 * <p>这是「工作流/编排」可观测性的核心：不是把一次问答包装成按钮，
 * 而是把条件路由、双路检索、融合重排、生成、引用校验都拆成可追踪的节点。</p>
 */
@Data
public class WorkflowTrace {

    private String engine = "local";
    private String engineLabel = "本地 DAG 编排";
    private String engineNote = "";
    private String requestedMode = "";
    private String route = "";
    private String degradeNote = "";
    private long totalMs;
    private final long startNanos = System.nanoTime();
    private final List<Step> steps = new ArrayList<>();

    @Data
    public static class Step {
        private String id;
        private String name;
        private String type;
        private String status;
        private long durationMs;
        private String summary;
        private Map<String, Object> details = new LinkedHashMap<>();
    }

    /** 记一个已完成的节点；details 为空时传 null */
    public Step record(String id, String name, String type, String status,
                       long durationMs, String summary, Map<String, Object> details) {
        Step step = new Step();
        step.setId(id);
        step.setName(name);
        step.setType(type);
        step.setStatus(status);
        step.setDurationMs(durationMs);
        step.setSummary(summary == null ? "" : summary);
        if (details != null) {
            step.setDetails(details);
        }
        steps.add(step);
        return step;
    }

    /** 计时执行一个节点，异常会被记录成 failed 后原样抛出 */
    public <T> T step(String id, String name, String type, Supplier<T> work,
                      java.util.function.Function<T, String> summary) {
        long start = System.nanoTime();
        try {
            T result = work.get();
            record(id, name, type, "success", cost(start), summary.apply(result), null);
            return result;
        } catch (RuntimeException e) {
            Map<String, Object> details = new LinkedHashMap<>();
            details.put("error", e.getMessage() == null ? e.getClass().getName() : e.getMessage());
            record(id, name, type, "failed", cost(start), "节点执行失败：" + e.getMessage(), details);
            throw e;
        }
    }

    public void finish() {
        totalMs = cost(startNanos);
    }

    public Map<String, Object> payload() {
        finish();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("engine", engine);
        data.put("engineLabel", engineLabel);
        data.put("engineNote", engineNote);
        data.put("requestedMode", requestedMode);
        data.put("route", route);
        data.put("degradeNote", degradeNote);
        data.put("totalMs", totalMs);
        data.put("stepCount", steps.size());
        data.put("steps", steps);
        return data;
    }

    private static long cost(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000L;
    }
}
