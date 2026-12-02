package com.wms.mapper;

import com.wms.entity.InboundDocument;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

@Mapper
public interface InboundDocumentMapper {

    int insert(InboundDocument document);

    int deleteById(@Param("id") Long id);

    int updateById(InboundDocument document);

    InboundDocument selectById(@Param("id") Long id);

    InboundDocument selectByIdForUpdate(@Param("id") Long id);

    List<InboundDocument> selectAll();

    List<InboundDocument> selectPage(@Param("offset") int offset,
                                     @Param("pageSize") int pageSize,
                                     @Param("inboundNo") String inboundNo,
                                     @Param("status") String status,
                                     @Param("inboundType") String inboundType,
                                     @Param("storageId") Long storageId);

    int count(@Param("inboundNo") String inboundNo,
              @Param("status") String status,
              @Param("inboundType") String inboundType,
              @Param("storageId") Long storageId);

    List<InboundDocument> selectByPoId(@Param("poId") Long poId);

    int countByStorageId(@Param("storageId") Long storageId);

    List<Map<String, Object>> countByDay(@Param("days") int days);

    /**
     * 根据状态统计入库单数量
     */
    int countByStatus(@Param("status") String status);
}
