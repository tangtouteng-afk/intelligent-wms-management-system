package com.wms.graph;

import org.springframework.stereotype.Component;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 最长区间实体、句内谓词及原文证据；共现不作为业务事实。 */
@Component
public class KnowledgeExtractor {
    private static final Map<String, String> TERMS = new LinkedHashMap<>();
    private static final Pattern CODE = Pattern.compile(
            "(?<![A-Za-z0-9-])([A-Z]{1,8}(?:-[A-Z0-9]{1,12}){1,4})(?![A-Za-z0-9-])");
    private static final Pattern QUOTED = Pattern.compile("[《\"]([^》\"\n]{2,40})[》\"]");
    private static final Pattern VERB = Pattern.compile(
            "负责|审核|审批|提交|生成|填写|录入|属于|隶属|包含|包括|存放于|存放|位于|使用|采用|通知|校验|核对|管理|对接|同步");
    private static final Pattern NEGATIVE = Pattern.compile("不得|禁止|不能|不可|不允许|无需|不必|尚未|没有|未|不");

    static {
        terms("角色", "库管员 仓管员 质检员 采购员 管理员 审核员 操作员 仓库主管 财务人员 叉车司机");
        terms("部门", "仓储部 采购部 质检部 财务部 生产部 销售部 仓储中心 质量管理部");
        terms("单据", "采购订单 采购单 入库单 出库单 领料单 盘点单 退货单 调拨单 送货单 检验单 质检报告 物料台账");
        terms("流程", "采购入库 成品入库 领料出库 销售出库 入库 出库 盘点 调拨 退货 验收 上架 拣货 复核 质检");
        terms("物料", "电压表 电流表 互感器 传感器 温度探头 电阻 电容 螺栓 原材料 成品 半成品");
        terms("规则", "安全库存 先进先出 批次追溯 库存预警 权限分级 库存上限 库存下限");
        terms("库区", "收货区 存储区 拣货区 发货区 待检区 不合格品区 退货区 A区 B区 C区 立体库 平库");
        terms("系统", "WMS ERP MES OA SAP");
    }

    private static void terms(String type, String text) {
        for (String name : text.split(" ")) TERMS.put(name, type);
    }

    public GraphData extract(String text, int maxEntities) {
        GraphData result = new GraphData();
        if (text == null || text.isBlank()) return result;
        Map<String, GraphData.Entity> entities = new LinkedHashMap<>();
        Map<String, GraphData.Relation> relations = new LinkedHashMap<>();
        for (String raw : text.split("[。！？；;，,\\r\\n]+")) {
            for (int start = 0; start < raw.length(); start += 800) {
                String clause = raw.substring(start, Math.min(start + 800, raw.length())).trim();
                List<Span> spans = detect(clause);
                for (Span span : spans) {
                    GraphData.Entity entity = entities.computeIfAbsent(span.name,
                            n -> new GraphData.Entity(n, span.type, 0));
                    entity.setCount(entity.getCount() + 1);
                }
                Span subject = null;
                for (int i = 0; i + 1 < spans.size(); i++) {
                    Span left = spans.get(i), right = spans.get(i + 1);
                    String gap = clause.substring(left.end, right.start);
                    Span source = left, target = right;
                    String type = "共现";
                    Matcher verb = VERB.matcher(gap);
                    if (gap.contains("由")) {
                        String suffix = clause.substring(right.end,
                                i + 2 < spans.size() ? spans.get(i + 2).start : clause.length());
                        Matcher passive = VERB.matcher(suffix);
                        if (passive.find()) {
                            source = right;
                            target = left;
                            type = negated(gap + suffix.substring(0, passive.start()), passive.group());
                        }
                    } else if (verb.find()) {
                        type = negated(gap.substring(0, verb.start()), verb.group());
                        if (subject != null && gap.matches("^(?:并|且|同时).*")) source = subject;
                        subject = source;
                    }
                    String key = source.name + "\u0000" + type + "\u0000" + target.name;
                    GraphData.Relation relation = relations.get(key);
                    if (relation == null) {
                        relation = new GraphData.Relation(source.name, target.name, type, 0, clause);
                        relations.put(key, relation);
                    }
                    relation.setWeight(relation.getWeight() + 1);
                }
            }
        }
        List<GraphData.Entity> ranked = new ArrayList<>(entities.values());
        ranked.sort(Comparator.comparingInt(GraphData.Entity::getCount).reversed()
                .thenComparing(GraphData.Entity::getName));
        int cap = Math.max(1, maxEntities);
        result.setTruncated(ranked.size() > cap);
        Set<String> kept = new HashSet<>();
        for (GraphData.Entity entity : ranked.subList(0, Math.min(cap, ranked.size()))) {
            result.getEntities().add(entity);
            kept.add(entity.getName());
        }
        for (GraphData.Relation relation : relations.values()) {
            if (kept.contains(relation.getSource()) && kept.contains(relation.getTarget())) {
                result.getRelations().add(relation);
            }
        }
        return result;
    }

    public List<String> detectNames(String text) {
        List<String> names = new ArrayList<>();
        if (text != null) for (Span span : detect(text)) if (!names.contains(span.name)) names.add(span.name);
        return names;
    }

    private static String negated(String prefix, String verb) {
        Matcher matcher = NEGATIVE.matcher(prefix);
        return matcher.find() ? matcher.group() + verb : verb;
    }

    private List<Span> detect(String text) {
        List<Span> candidates = new ArrayList<>();
        for (Map.Entry<String, String> term : TERMS.entrySet()) {
            int position = 0;
            while ((position = text.indexOf(term.getKey(), position)) >= 0) {
                candidates.add(new Span(position, position + term.getKey().length(), term.getKey(), term.getValue()));
                position += term.getKey().length();
            }
        }
        Matcher code = CODE.matcher(text);
        while (code.find()) {
            long placeholders = Arrays.stream(code.group(1).split("-"))
                    .filter(s -> s.equals("XX") || s.equals("YY") || s.equals("ZZ")).count();
            if (placeholders < 2) candidates.add(new Span(code.start(), code.end(), code.group(1), "编码"));
        }
        Matcher quoted = QUOTED.matcher(text);
        while (quoted.find()) candidates.add(new Span(quoted.start(), quoted.end(), quoted.group(1), "文档"));
        candidates.sort(Comparator.comparingInt((Span s) -> s.end - s.start).reversed()
                .thenComparingInt(s -> s.start));
        List<Span> accepted = new ArrayList<>();
        for (Span candidate : candidates) {
            if (accepted.stream().noneMatch(s -> candidate.start < s.end && s.start < candidate.end)) accepted.add(candidate);
        }
        accepted.sort(Comparator.comparingInt(s -> s.start));
        return accepted;
    }

    private static final class Span {
        private final int start;
        private final int end;
        private final String name;
        private final String type;

        private Span(int start, int end, String name, String type) {
            this.start = start;
            this.end = end;
            this.name = name;
            this.type = type;
        }
    }
}
