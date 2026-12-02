package com.wms.graph;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 一个文档抽取出的图谱数据（阶段2 任务3）。
 *
 * <p>实体按名称和类型归一化。关系保留方向、否定词、频次和完整证据句，
 * 无明确谓词的共现边只用于可视化。truncated 标识实体上限造成的裁剪。</p>
 */
@Data
public class GraphData {

    private boolean truncated;

    private final List<Entity> entities = new ArrayList<Entity>();

    private final List<Relation> relations = new ArrayList<Relation>();

    /** 文档内实体：name 为清洗后的名称，count 为出现次数 */
    @Data
    public static class Entity {
        private String name;
        private String type;
        private int count;

        public Entity() {
        }

        public Entity(String name, String type, int count) {
            this.name = name;
            this.type = type;
            this.count = count;
        }
    }

    /** 文档内关系：source/target 为实体名称，type 为关系类型，evidence 为首个证据句 */
    @Data
    public static class Relation {
        private String source;
        private String target;
        private String type;
        private int weight;
        private String evidence;

        public Relation() {
        }

        public Relation(String source, String target, String type, int weight, String evidence) {
            this.source = source;
            this.target = target;
            this.type = type;
            this.weight = weight;
            this.evidence = evidence;
        }
    }

    public boolean isEmpty() {
        return entities.isEmpty();
    }
}
