package com.wms.mapper;

import com.wms.entity.FaceFeature;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/** 人脸特征持久化；所有按用户操作的 SQL 都带 user_id 条件，防止越权。 */
@Mapper
public interface FaceFeatureMapper {

    String COLUMNS = "id, user_id, feature, note, created_time, updated_time";

    @Select("SELECT " + COLUMNS + " FROM face_feature WHERE user_id = #{userId} ORDER BY created_time DESC")
    List<FaceFeature> selectByUserId(@Param("userId") Long userId);

    /** 仅 1:N 刷脸登录使用；结果只用于计算相似度，不对外暴露向量 */
    @Select("SELECT " + COLUMNS + " FROM face_feature")
    List<FaceFeature> selectAll();

    @Select("SELECT " + COLUMNS + " FROM face_feature WHERE id = #{id} AND user_id = #{userId}")
    FaceFeature selectByIdAndUser(@Param("id") Long id, @Param("userId") Long userId);

    @Insert("INSERT INTO face_feature (user_id, feature, note) VALUES (#{userId}, #{feature}, #{note})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(FaceFeature record);

    @Update("UPDATE face_feature SET feature = #{feature}, note = #{note} "
            + "WHERE id = #{id} AND user_id = #{userId}")
    int updateByIdAndUser(FaceFeature record);

    @Delete("DELETE FROM face_feature WHERE id = #{id} AND user_id = #{userId}")
    int deleteByIdAndUser(@Param("id") Long id, @Param("userId") Long userId);

    @Delete("DELETE FROM face_feature WHERE user_id = #{userId}")
    int deleteByUserId(@Param("userId") Long userId);
}
