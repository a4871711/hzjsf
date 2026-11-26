package com.dlc.modules.api.dao;

import com.dlc.modules.api.entity.StudentCertification;
import org.apache.ibatis.annotations.Param;
import java.util.List;
import java.util.Map;

public interface StudentCertificationDao {
    Long lockMember(@Param("userId") Long userId);
    StudentCertification latest(@Param("userId") Long userId);
    StudentCertification findById(@Param("id") Long id);
    int insert(StudentCertification application);
    int review(@Param("id") Long id, @Param("status") int status,
               @Param("rejectReason") String rejectReason, @Param("reviewerId") Long reviewerId,
               @Param("graduationDate") String graduationDate, @Param("today") String today,
               @Param("certifiedDate") String certifiedDate, @Param("expiresDate") String expiresDate);
    int changeStatus(@Param("id") Long id, @Param("expectedStatus") int expectedStatus,
                     @Param("status") int status, @Param("operatorId") Long operatorId);
    List<Map<String, Object>> queryList(Map<String, Object> params);
    int queryTotal(Map<String, Object> params);
}
