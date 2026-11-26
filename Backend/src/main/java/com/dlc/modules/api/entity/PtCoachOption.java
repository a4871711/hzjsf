package com.dlc.modules.api.entity;

import java.io.Serializable;

/**
 * 会员端可预约教练选项（供 listByProduct 展示，需求 8.3 交集计算结果）。
 *
 * @author claude
 */
public class PtCoachOption implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long id;
    private String coachName;
    private String mobile;
    private String avatarUrl;
    private String coachLevel;
    private String intro;
    private Integer sortNo;
    private Integer coachType;
    private Integer totalLessonCount;
    private Integer commentCount;
    private java.math.BigDecimal comprehensiveScore;
    private java.math.BigDecimal positiveRate;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getCoachName() { return coachName; }
    public void setCoachName(String coachName) { this.coachName = coachName; }

    public String getMobile() { return mobile; }
    public void setMobile(String mobile) { this.mobile = mobile; }

    public String getAvatarUrl() { return avatarUrl; }
    public void setAvatarUrl(String avatarUrl) { this.avatarUrl = avatarUrl; }

    public String getCoachLevel() { return coachLevel; }
    public void setCoachLevel(String coachLevel) { this.coachLevel = coachLevel; }

    public String getIntro() { return intro; }
    public void setIntro(String intro) { this.intro = intro; }

    public Integer getSortNo() { return sortNo; }
    public void setSortNo(Integer sortNo) { this.sortNo = sortNo; }

    public Integer getCoachType() { return coachType; }
    public void setCoachType(Integer coachType) { this.coachType = coachType; }

    public Integer getTotalLessonCount() { return totalLessonCount; }
    public void setTotalLessonCount(Integer totalLessonCount) { this.totalLessonCount = totalLessonCount; }

    public Integer getCommentCount() { return commentCount; }
    public void setCommentCount(Integer commentCount) { this.commentCount = commentCount; }

    public java.math.BigDecimal getComprehensiveScore() { return comprehensiveScore; }
    public void setComprehensiveScore(java.math.BigDecimal comprehensiveScore) { this.comprehensiveScore = comprehensiveScore; }

    public java.math.BigDecimal getPositiveRate() { return positiveRate; }
    public void setPositiveRate(java.math.BigDecimal positiveRate) { this.positiveRate = positiveRate; }
}
