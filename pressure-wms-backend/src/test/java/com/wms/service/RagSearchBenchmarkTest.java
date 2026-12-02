package com.wms.service;

import com.wms.entity.RagChunk;
import com.wms.mapper.RagChunkMapper;
import com.wms.rag.JdbcVectorStore;
import com.wms.rag.RagProperties;
import com.wms.rag.VectorCodec;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

@EnabledIfSystemProperty(named = "rag.benchmark", matches = "true")
class RagSearchBenchmarkTest {
    @Test
    void measureExactSearchWithInMemoryPages() {
        var topics = List.of("库存预警阈值", "质检不合格出库", "领料退料原因");
        var random = new Random(42);
        float[] background = new float[512];
        for (int i = 0; i < background.length; i++) background[i] = random.nextFloat();
        String noise = VectorCodec.join(VectorCodec.normalize(background));
        for (int size : List.of(1000, 10000, 50000)) {
            var props = new RagProperties();
            props.setMaxSearchChunks(size);
            var rows = new ArrayList<RagChunk>(size);
            for (int i = 0; i < size; i++) {
                var row = new RagChunk();
                row.setId(i + 1L);
                row.setDocId(i + 1L);
                row.setEmbedding(noise);
                row.setContent("日常仓储操作记录");
                int topic = i - (size - topics.size());
                if (topic >= 0) {
                    float[] evidence = new float[512];
                    evidence[topic] = 1;
                    row.setEmbedding(VectorCodec.join(evidence));
                    row.setContent(topics.get(topic));
                }
                rows.add(row);
            }
            var mapper = mock(RagChunkMapper.class);
            when(mapper.countByOwner(1L)).thenReturn((long) size);
            when(mapper.selectSearchPage(eq(1L), anyLong(), anyInt())).thenAnswer(call -> {
                long after = call.getArgument(1);
                int pageSize = call.getArgument(2);
                return rows.subList((int) after, Math.min(size, (int) after + pageSize));
            });
            var store = new JdbcVectorStore(mapper, props);
            long[] elapsed = new long[21];
            for (int i = 0; i < elapsed.length + 3; i++) {
                int topic = i % topics.size();
                float[] query = new float[512];
                query[topic] = 1;
                long start = System.nanoTime();
                var hits = store.search(1, query, topics.get(topic), 5, 0);
                if (i >= 3) elapsed[i - 3] = System.nanoTime() - start;
                long expected = size - topics.size() + topic + 1;
                assertTrue(hits.stream().anyMatch(hit -> hit.getDocId() == expected));
            }
            Arrays.sort(elapsed);
            System.out.printf("RAG baseline chunks=%d p95Ms=%.1f expectedSourceHits=21/21%n",
                    size, elapsed[19] / 1_000_000.0);
        }
    }
}
