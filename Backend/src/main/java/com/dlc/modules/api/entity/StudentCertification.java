package com.dlc.modules.api.entity;

/** 学生认证申请。状态由后端维护，毕业日期按 yyyy-MM-dd 保存。 */
public class StudentCertification {
    public static final int PENDING = 1;
    public static final int APPROVED = 2;
    public static final int REJECTED = 3;
    public static final int EXPIRED = 4;
    public static final int CANCELLED = 5;
    public static final int FROZEN = 6;
    public static final int BLACKLISTED = 7;

    private Long id;
    private Long userId;
    private String realName;
    private String schoolName;
    private String graduationDate;
    private String certifiedDate;
    private String expiresDate;
    private String photoKey;
    private Integer status;
    private String rejectReason;
    private Long reviewerId;
    private String reviewedAt;
    private String createTime;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public String getRealName() { return realName; }
    public void setRealName(String realName) { this.realName = realName; }
    public String getSchoolName() { return schoolName; }
    public void setSchoolName(String schoolName) { this.schoolName = schoolName; }
    public String getGraduationDate() { return graduationDate; }
    public void setGraduationDate(String graduationDate) { this.graduationDate = graduationDate; }
    public String getCertifiedDate() { return certifiedDate; }
    public void setCertifiedDate(String certifiedDate) { this.certifiedDate = certifiedDate; }
    public String getExpiresDate() { return expiresDate; }
    public void setExpiresDate(String expiresDate) { this.expiresDate = expiresDate; }
    public String getPhotoKey() { return photoKey; }
    public void setPhotoKey(String photoKey) { this.photoKey = photoKey; }
    public Integer getStatus() { return status; }
    public void setStatus(Integer status) { this.status = status; }
    public String getRejectReason() { return rejectReason; }
    public void setRejectReason(String rejectReason) { this.rejectReason = rejectReason; }
    public Long getReviewerId() { return reviewerId; }
    public void setReviewerId(Long reviewerId) { this.reviewerId = reviewerId; }
    public String getReviewedAt() { return reviewedAt; }
    public void setReviewedAt(String reviewedAt) { this.reviewedAt = reviewedAt; }
    public String getCreateTime() { return createTime; }
    public void setCreateTime(String createTime) { this.createTime = createTime; }
}
