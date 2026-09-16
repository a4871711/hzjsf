package com.dlc.modules.api.service;

/** 管理员和授课教练改签已有预约；会员端不开放。 */
public interface PrivateAppointmentRescheduleService {
    void rescheduleByAdmin(Long appointmentId, String date, String startTime, Long operatorId, String storeIds);

    void rescheduleByCoach(Long appointmentId, String date, String startTime, Long userId);
}
