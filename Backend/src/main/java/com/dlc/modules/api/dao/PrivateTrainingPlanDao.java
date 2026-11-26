package com.dlc.modules.api.dao;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.springframework.stereotype.Repository;
import java.util.Map;

@Mapper
@Repository
public interface PrivateTrainingPlanDao {
    Map<String, Object> appointment(@Param("id") Long id);
    Map<String, Object> find(@Param("appointmentId") Long appointmentId);
    Map<String, Object> lock(@Param("appointmentId") Long appointmentId);
    int insert(@Param("appointmentId") Long appointmentId, @Param("content") String content,
               @Param("userId") Long userId);
    int update(@Param("appointmentId") Long appointmentId, @Param("content") String content,
               @Param("userId") Long userId, @Param("version") Integer version);
}
