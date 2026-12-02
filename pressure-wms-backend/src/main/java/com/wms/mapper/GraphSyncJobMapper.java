package com.wms.mapper;

import com.wms.graph.GraphSyncJob;
import org.apache.ibatis.annotations.*;
import java.util.List;

@Mapper
public interface GraphSyncJobMapper {
    @Insert("INSERT INTO kg_sync_job(owner_user_id,document_id,requested_version) VALUES(#{owner},#{doc},1) "
            + "ON DUPLICATE KEY UPDATE requested_version=requested_version+1,attempts=0,next_attempt_at=CURRENT_TIMESTAMP")
    void enqueue(@Param("owner") long owner, @Param("doc") long doc);

    @Select("SELECT * FROM kg_sync_job WHERE owner_user_id=#{owner} AND document_id=#{doc} FOR UPDATE")
    GraphSyncJob lock(@Param("owner") long owner, @Param("doc") long doc);

    @Select("SELECT * FROM kg_sync_job WHERE requested_version>synced_version "
            + "AND next_attempt_at<=CURRENT_TIMESTAMP ORDER BY next_attempt_at,owner_user_id,document_id LIMIT 20")
    List<GraphSyncJob> due();

    @Update("UPDATE kg_sync_job SET synced_version=#{version},attempts=0,last_error='',"
            + "synced_at=CURRENT_TIMESTAMP WHERE owner_user_id=#{owner} AND document_id=#{doc}")
    void complete(@Param("owner") long owner, @Param("doc") long doc, @Param("version") long version);

    @Update("UPDATE kg_sync_job SET attempts=attempts+1,last_error='图谱同步失败，系统将自动重试',"
            + "next_attempt_at=TIMESTAMPADD(SECOND,#{delay},CURRENT_TIMESTAMP) "
            + "WHERE owner_user_id=#{owner} AND document_id=#{doc}")
    void failed(@Param("owner") long owner, @Param("doc") long doc, @Param("delay") int delay);

    @Select("SELECT document_id FROM kg_sync_job WHERE owner_user_id=#{owner} AND requested_version>synced_version")
    List<Long> pendingIds(@Param("owner") long owner);

    @Select("SELECT * FROM kg_sync_job WHERE owner_user_id=#{owner} AND requested_version>synced_version "
            + "ORDER BY document_id LIMIT 100")
    List<GraphSyncJob> pending(@Param("owner") long owner);
}
