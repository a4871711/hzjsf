package com.dlc.modules.api.service;

import com.dlc.modules.api.entity.StudentCertification;
import java.util.List;
import java.util.Map;

public interface StudentCertificationService {
    boolean isStudent(Long userId);
    Map<String, Object> myStatus(Long userId);
    void submit(Long userId, StudentCertification form);
    StudentCertification detail(Long id);
    void review(Long id, boolean approved, String rejectReason, String graduationDate, Long reviewerId);
    List<Map<String, Object>> queryList(Map<String, Object> params);
    int queryTotal(Map<String, Object> params);
    int displayStatus(StudentCertification application);
    void changeStatus(Long id, String action, Long operatorId);
}
