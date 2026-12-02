package com.wms.mapper;

import com.wms.entity.RagDocument;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/** 私有知识库文档；除按主键+属主外不提供任何跨用户查询。 */
@Mapper
public interface RagDocumentMapper {

    /** 列表查询不返回 content / text_content，避免把文件字节和全文带进列表接口 */
    String METADATA = "id, owner_user_id, filename, file_type, file_size, chunk_count, "
            + "status, error_msg, note, created_time, updated_time";

    @Select("SELECT " + METADATA + " FROM rag_document WHERE owner_user_id = #{ownerId} "
            + "ORDER BY created_time DESC, id DESC")
    List<RagDocument> selectByOwner(@Param("ownerId") Long ownerId);

    @Select("SELECT " + METADATA + " FROM rag_document WHERE id = #{id} AND owner_user_id = #{ownerId}")
    RagDocument selectByIdAndOwner(@Param("id") Long id, @Param("ownerId") Long ownerId);

    @Select("SELECT id, owner_user_id, filename, file_type, file_size, content, text_content, "
            + "revision, chunk_count, status, error_msg, note FROM rag_document "
            + "WHERE id = #{id} AND owner_user_id = #{ownerId}")
    RagDocument selectFileByIdAndOwner(@Param("id") Long id, @Param("ownerId") Long ownerId);

    @Insert("INSERT INTO rag_document (owner_user_id, filename, file_type, file_size, content, "
            + "text_content, chunk_count, status, error_msg, note) VALUES "
            + "(#{ownerUserId}, #{filename}, #{fileType}, #{fileSize}, #{content}, "
            + "#{textContent}, #{chunkCount}, #{status}, #{errorMsg}, #{note})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(RagDocument document);

    @Update("UPDATE rag_document SET filename = #{filename}, file_type = #{fileType}, "
            + "file_size = #{fileSize}, content = #{content}, text_content = #{textContent}, "
            + "chunk_count = #{chunkCount}, status = #{status}, error_msg = #{errorMsg}, "
            + "note = #{note}, revision = revision + 1 WHERE id = #{id} AND owner_user_id = #{ownerUserId} AND revision = #{revision}")
    int updateByIdAndOwner(RagDocument document);

    @Select("SELECT id FROM rag_document WHERE id = #{id} AND owner_user_id = #{ownerId} FOR UPDATE")
    Long lockOwnedId(@Param("id") Long id, @Param("ownerId") Long ownerId);

    @Delete("DELETE FROM rag_document WHERE id = #{id} AND owner_user_id = #{ownerId}")
    int deleteByIdAndOwner(@Param("id") Long id, @Param("ownerId") Long ownerId);

    @Select("SELECT COUNT(*) FROM rag_document WHERE owner_user_id = #{ownerId}")
    long countByOwner(@Param("ownerId") Long ownerId);
}
