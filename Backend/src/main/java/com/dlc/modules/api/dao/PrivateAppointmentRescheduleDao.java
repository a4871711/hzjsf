package com.dlc.modules.api.dao;

import com.dlc.modules.api.entity.PtPrivateAppointmentEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.springframework.stereotype.Repository;

@Mapper
@Repository
public interface PrivateAppointmentRescheduleDao {
    int countOccupiedExcluding(@Param("appointmentId") Long appointmentId, @Param("coachId") Long coachId,
                                @Param("date") String date, @Param("startTime") String startTime,
                                @Param("endTime") String endTime);

    int countOccupiedOtherStoreExcluding(@Param("appointmentId") Long appointmentId, @Param("coachId") Long coachId,
                                         @Param("date") String date, @Param("startTime") String startTime,
                                         @Param("endTime") String endTime, @Param("storeId") Long storeId);

    int countMemberOverlapExcluding(@Param("appointmentId") Long appointmentId, @Param("memberId") Long memberId,
                                    @Param("date") String date, @Param("startTime") String startTime,
                                    @Param("endTime") String endTime);

    int updateTime(PtPrivateAppointmentEntity appointment);
}
