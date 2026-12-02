package com.wms.service;

import com.wms.entity.RagChunk;
import com.wms.mapper.RagChunkMapper;
import com.wms.rag.JdbcVectorStore;
import com.wms.rag.RagProperties;
import com.wms.rag.VectorCodec;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RagRetrievalCapacityTest {
    @Test
    void bestEvidenceOnTheLastPageIsRetainedAndAllQueriesStayWithinOwner() {
        var mapper=mock(RagChunkMapper.class); var props=new RagProperties(); props.setSearchPageSize(2);
        when(mapper.countByOwner(7L)).thenReturn(3L);
        when(mapper.selectSearchPage(7L,0,2)).thenReturn(List.of(chunk(1,0.1f),chunk(2,0.2f)));
        when(mapper.selectSearchPage(7L,2,2)).thenReturn(List.of(chunk(3,1f)));
        var hits=new JdbcVectorStore(mapper,props).search(7,new float[]{1,0},"pressure",1,0);
        assertEquals(1,hits.size()); assertEquals(3,hits.get(0).getDocId());
        verify(mapper,never()).selectByOwner(anyLong());
        verify(mapper).selectSearchPage(7L,2,2);
    }

    @Test
    void overCapacityFailsExplicitlyBeforeLoadingVectors() {
        var mapper=mock(RagChunkMapper.class); var props=new RagProperties(); props.setMaxSearchChunks(2);
        when(mapper.countByOwner(7L)).thenReturn(3L);
        assertTrue(assertThrows(IllegalArgumentException.class,()->new JdbcVectorStore(mapper,props).search(7,new float[]{1},"q",5,0)).getMessage().contains("未截断"));
        verify(mapper,never()).selectSearchPage(anyLong(),anyLong(),anyInt());
    }

    @Test
    void fixedOfflineWarehouseQuestionsRetrieveTheExpectedEvidence() {
        var mapper=mock(RagChunkMapper.class); var props=new RagProperties();
        var stock=chunk(1,0); stock.setContent("压力表批次库存请按库位查询，预警阈值为20件。"); stock.setEmbedding("0,1");
        var qc=chunk(2,0); qc.setContent("压力表质检不合格不得出库，复检通过后方可发货。"); qc.setEmbedding("0,1");
        var returns=chunk(3,0); returns.setContent("生产退料数量不得超过领料实发数量，退料必须填写原因。"); returns.setEmbedding("0,1");
        when(mapper.selectSearchPage(7L,0,256)).thenReturn(List.of(stock,qc,returns));
        var store=new JdbcVectorStore(mapper,props);
        for(var sample:List.of(new Object[]{"库存预警阈值",1L},new Object[]{"质检不合格出库",2L},new Object[]{"退料数量原因",3L})) {
            assertEquals(sample[1],store.search(7,new float[]{1,0},(String)sample[0],1,0).get(0).getDocId());
        }
    }

    @Test
    void tenThousandChunksAreScannedInBoundedPagesWithoutDroppingTheBestLastChunk() {
        var mapper=mock(RagChunkMapper.class);var props=new RagProperties();
        when(mapper.countByOwner(7L)).thenReturn(10000L);
        when(mapper.selectSearchPage(eq(7L),anyLong(),eq(256))).thenAnswer(call -> {
            long after=call.getArgument(1);var page=new java.util.ArrayList<RagChunk>();
            for(long id=after+1;id<=Math.min(after+256,10000);id++) page.add(chunk(id,id==10000?1f:0.1f));
            return page;
        });
        assertEquals(10000,new JdbcVectorStore(mapper,props).search(7,new float[]{1,0},"",5,0).get(0).getDocId());
        verify(mapper,times(40)).selectSearchPage(eq(7L),anyLong(),eq(256));
    }

    private static RagChunk chunk(long id,float relevance) {
        var row=new RagChunk();row.setId(id);row.setDocId(id);row.setOwnerUserId(7L);row.setChunkIndex(0);
        row.setContent("document "+id);row.setFilename("doc"+id+".txt");
        row.setEmbedding(VectorCodec.join(new float[]{relevance,(float)Math.sqrt(1-relevance*relevance)}));return row;
    }
}
