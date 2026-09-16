package com.dlc.modules.sys.entity;

import java.io.Serializable;
import java.util.Date;

/**
 * 私教教练等级表 pt_coach_level
 *
 * @author claude
 */
public class PtCoachLevelEntity implements Serializable {
    private static final long serialVersionUID = 1L;

    /** 主键ID */
    private Long id;
    /** 等级名称 */
    private String levelName;
    /** 排序权重，越大越靠前 */
    private Integer sortNo;
    /** 是否默认：0否 1是 */
    private Integer isDefault;
    /** 状态：0停用 1启用 */
    private Integer status;
    private Long createdBy;
    private Date createdAt;
    private Long updatedBy;
    private Date updatedAt;
    /** 是否删除：0否 1是 */
    private Integer deleted;
    /** 非持久字段：当前等级关联的未删除教练数 */
    private Integer coachCount;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getLevelName() { return levelName; }
    public void setLevelName(String levelName) { this.levelName = levelName; }

    public Integer getSortNo() { return sortNo; }
    public void setSortNo(Integer sortNo) { this.sortNo = sortNo; }

    public Integer getIsDefault() { return isDefault; }
    public void setIsDefault(Integer isDefault) { this.isDefault = isDefault; }

    public Integer getStatus() { return status; }
    public void setStatus(Integer status) { this.status = status; }

    public Long getCreatedBy() { return createdBy; }
    public void setCreatedBy(Long createdBy) { this.createdBy = createdBy; }

    public Date getCreatedAt() { return createdAt; }
    public void setCreatedAt(Date createdAt) { this.createdAt = createdAt; }

    public Long getUpdatedBy() { return updatedBy; }
    public void setUpdatedBy(Long updatedBy) { this.updatedBy = updatedBy; }

    public Date getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Date updatedAt) { this.updatedAt = updatedAt; }

    public Integer getDeleted() { return deleted; }
    public void setDeleted(Integer deleted) { this.deleted = deleted; }

    public Integer getCoachCount() { return coachCount; }
    public void setCoachCount(Integer coachCount) { this.coachCount = coachCount; }
    /** 0~100；NULL表示尚未配置，禁止静默视为0 */
    private java.math.BigDecimal lessonCommissionRate;
    public java.math.BigDecimal getLessonCommissionRate() { return lessonCommissionRate; }
    public void setLessonCommissionRate(java.math.BigDecimal value) { lessonCommissionRate=value; }

}
