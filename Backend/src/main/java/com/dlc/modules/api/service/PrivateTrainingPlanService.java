package com.dlc.modules.api.service;

import java.util.Map;

public interface PrivateTrainingPlanService {
    Map<String, Object> detail(Long userId, Long appointmentId);
    Map<String, Object> save(Long userId, Long appointmentId, Integer version, String content);
    Map<String, Object> detailForAdmin(Long appointmentId, String storeIds);
}
