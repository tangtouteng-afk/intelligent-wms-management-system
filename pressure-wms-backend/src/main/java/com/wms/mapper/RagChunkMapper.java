package com.wms.mapper;

import com.wms.entity.RagChunk;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/** 向量分块持久化；所有操作都带 owner_user_id 隔离。 */
@Mapper
public interface RagChunkMapper {

    /** join 出文件名供引用展示，embedding 只在服务端内存里参与计算 */
    @Select("SELECT c.doc_id, c.owner_user_id, c.chunk_index, c.content, c.embedding, d.filename "
            + "FROM rag_chunk c JOIN rag_document d ON d.id = c.doc_id "
            + "WHERE c.owner_user_id = #{ownerId}")
    List<RagChunk> selectByOwner(@Param("ownerId") Long ownerId);

    @Select("SELECT c.id,c.doc_id,c.owner_user_id,c.chunk_index,c.content,c.embedding,d.filename "
            + "FROM rag_chunk c JOIN rag_document d ON d.id=c.doc_id AND d.owner_user_id=c.owner_user_id "
            + "WHERE c.owner_user_id=#{ownerId} AND c.id > #{afterId} ORDER BY c.id LIMIT #{limit}")
    List<RagChunk> selectSearchPage(@Param("ownerId") Long ownerId, @Param("afterId") long afterId, @Param("limit") int limit);

    @Insert("<script>"
            + "INSERT INTO rag_chunk (doc_id, owner_user_id, chunk_index, content, embedding) VALUES "
            + "<foreach collection='chunks' item='item' separator=','>"
            + "(#{item.docId}, #{item.ownerUserId}, #{item.chunkIndex}, #{item.content}, #{item.embedding})"
            + "</foreach></script>")
    int insertBatch(@Param("chunks") List<RagChunk> chunks);

    @Delete("DELETE FROM rag_chunk WHERE doc_id = #{docId} AND owner_user_id = #{ownerId}")
    int deleteByDocAndOwner(@Param("docId") Long docId, @Param("ownerId") Long ownerId);

    @Select("SELECT COUNT(*) FROM rag_chunk WHERE owner_user_id = #{ownerId}")
    long countByOwner(@Param("ownerId") Long ownerId);
}
