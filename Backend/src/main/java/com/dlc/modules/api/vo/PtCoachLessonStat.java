package com.dlc.modules.api.vo;

import java.io.Serializable;

/** 一个私教订单下，实际上课教练的有效完课课时汇总。 */
public class PtCoachLessonStat implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long coachId;
    private Integer finishedLessons;

    public Long getCoachId() {
        return coachId;
    }

    public void setCoachId(Long coachId) {
        this.coachId = coachId;
    }

    public Integer getFinishedLessons() {
        return finishedLessons;
    }

    public void setFinishedLessons(Integer finishedLessons) {
        this.finishedLessons = finishedLessons;
    }
}
