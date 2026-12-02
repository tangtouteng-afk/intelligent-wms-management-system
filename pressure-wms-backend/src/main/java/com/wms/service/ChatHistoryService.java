package com.wms.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.wms.entity.RagMessage;
import com.wms.mapper.RagMessageMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Map;

/** 两条消息原子保存；沿用 sources JSON 字段，兼容已有历史数据，无需改表。 */
@Service
@RequiredArgsConstructor
public class ChatHistoryService {
    private final RagMessageMapper messageMapper;
    private final ObjectMapper mapper = new ObjectMapper();

    @Transactional
    public void saveExchange(Long owner, String session, String question, Map<String, Object> response) {
        Map<String, Object> metadata = new LinkedHashMap<>();
        for (String key : new String[]{"sources", "graph", "workflow", "mode", "degradeNote"}) {
            if (response.containsKey(key)) {
                metadata.put(key, response.get(key));
            }
        }
        final String encoded;
        try {
            encoded = mapper.writeValueAsString(metadata);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("会话引用保存失败", e);
        }
        save(owner, session, "user", question, null);
        save(owner, session, "assistant", String.valueOf(response.get("answer")), encoded);
    }

    private void save(Long owner, String session, String role, String content, String sources) {
        RagMessage message = new RagMessage();
        message.setOwnerUserId(owner);
        message.setSessionId(session);
        message.setRole(role);
        message.setContent(content);
        message.setSources(sources);
        messageMapper.insert(message);
    }
}
