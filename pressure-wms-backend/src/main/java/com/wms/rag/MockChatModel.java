package com.wms.rag;

import java.util.ArrayList;
import java.util.List;

/**
 * 无 API Key 时的离线兜底：从检索资料里抽取片段，拼一份带引用编号的回答。
 *
 * <p>只是为了让「上传 → 检索 → 问答界面 → 引用」链路在断网/无 Key 环境下也能完整演示，
 * 不是大模型回答。配置 DEEPSEEK_API_KEY 后自动切换为 DeepSeek Chat API。</p>
 */
public class MockChatModel implements ChatModel {

    @Override
    public String mode() {
        return "mock";
    }

    @Override
    public String chat(String system, String user) {
        String question = "";
        List<String> references = new ArrayList<>();
        String[] lines = user == null ? new String[0] : user.split("\\r?\\n");
        for (String line : lines) {
            if (line.startsWith("问题：")) {
                question = line.substring("问题：".length()).trim();
            } else if (line.matches("^\\[\\d+\\].*")) {
                references.add(line.trim());
            }
        }

        StringBuilder answer = new StringBuilder();
        answer.append("【离线演示回答】当前未配置 DEEPSEEK_API_KEY，以下为隐私库抽取结果，"
                + "配置 Key 后将由 DeepSeek 生成完整回答。\n\n");
        answer.append("问题：").append(question).append("\n\n");
        if (references.isEmpty()) {
            answer.append("未在您的私有知识库中检索到相关资料，请先上传包含该内容的文档。");
        } else {
            answer.append("根据您的私有知识库，检索到以下相关内容：\n");
            int limit = Math.min(references.size(), 5);
            for (int i = 0; i < limit; i++) {
                answer.append(references.get(i)).append('\n');
            }
            answer.append("\n以上为检索片段原文，接入 DeepSeek 后会自动归纳并保留 [编号] 引用。");
        }
        return answer.toString();
    }
}
