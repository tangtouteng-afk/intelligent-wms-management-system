package com.wms.mapper;

import com.wms.entity.RagMessage;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

/** 问答会话记录；按用户 + 会话隔离。 */
@Mapper
public interface RagMessageMapper {

    @Select("SELECT role, LEFT(content, 500) AS content FROM (SELECT id, role, content FROM rag_chat_message "
            + "WHERE owner_user_id=#{ownerId} AND session_id=#{sessionId} ORDER BY id DESC LIMIT 6) recent ORDER BY id")
    List<RagMessage> selectRecentContext(@Param("ownerId") Long ownerId, @Param("sessionId") String sessionId);

    @Insert("INSERT INTO rag_chat_message (owner_user_id, session_id, role, content, sources) "
            + "VALUES (#{ownerUserId}, #{sessionId}, #{role}, #{content}, #{sources})")
    int insert(RagMessage message);

    @Select("SELECT id, owner_user_id, session_id, role, content, sources, created_time "
            + "FROM rag_chat_message WHERE owner_user_id = #{ownerId} AND session_id = #{sessionId} "
            + "ORDER BY created_time ASC, id ASC")
    List<RagMessage> selectBySession(@Param("ownerId") Long ownerId,
                                     @Param("sessionId") String sessionId);

    /**
     * 当前用户的历史会话列表：按最后一条消息倒序，标题取该会话里最早的一条提问。
     *
     * @param keyword 为 null 时返回全部会话；否则只保留「问题或回答」里包含该词的会话，
     *                并回带第一条命中消息作为摘要，用来在侧边栏里提示命中位置。
     */
    @Select("SELECT s.session_id AS sessionId, s.question_count AS questionCount, "
            + "s.message_count AS messageCount, s.updated_time AS updatedTime, "
            + "LEFT(q.content, 80) AS title, LEFT(h.content, 80) AS matchSnippet "
            + "FROM (SELECT m.session_id AS session_id, COUNT(*) AS message_count, "
            + "             SUM(CASE WHEN m.role = 'user' THEN 1 ELSE 0 END) AS question_count, "
            + "             MIN(CASE WHEN m.role = 'user' THEN m.id END) AS first_question_id, "
            + "             MIN(CASE WHEN #{keyword,jdbcType=VARCHAR} IS NULL "
            + "                       OR m.content LIKE CONCAT('%', #{keyword,jdbcType=VARCHAR}, '%') "
            + "                      THEN m.id END) AS first_match_id, "
            + "             MAX(m.id) AS last_id, "
            + "             DATE_FORMAT(MAX(m.created_time), '%Y-%m-%d %H:%i:%s') AS updated_time "
            + "      FROM rag_chat_message m WHERE m.owner_user_id = #{ownerId} "
            + "      GROUP BY m.session_id HAVING first_match_id IS NOT NULL "
            + "      ORDER BY last_id DESC LIMIT #{limit}) s "
            + "LEFT JOIN rag_chat_message q ON q.id = s.first_question_id "
            + "LEFT JOIN rag_chat_message h ON h.id = s.first_match_id "
            + "ORDER BY s.last_id DESC")
    List<Map<String, Object>> selectSessions(@Param("ownerId") Long ownerId,
                                             @Param("keyword") String keyword,
                                             @Param("limit") int limit);

    @Delete("DELETE FROM rag_chat_message WHERE owner_user_id = #{ownerId} AND session_id = #{sessionId}")
    int deleteBySession(@Param("ownerId") Long ownerId, @Param("sessionId") String sessionId);
}
