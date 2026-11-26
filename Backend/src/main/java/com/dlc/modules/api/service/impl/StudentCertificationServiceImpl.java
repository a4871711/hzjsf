package com.dlc.modules.api.service.impl;

import com.dlc.common.exception.RRException;
import com.dlc.modules.api.dao.StudentCertificationDao;
import com.dlc.modules.api.entity.StudentCertification;
import com.dlc.modules.api.service.StudentCertificateStorage;
import com.dlc.modules.api.service.StudentCertificationService;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate;
import java.time.Clock;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class StudentCertificationServiceImpl implements StudentCertificationService {
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");
    private Clock clock = Clock.system(BUSINESS_ZONE);
    @Autowired private StudentCertificationDao dao;
    @Autowired private StudentCertificateStorage storage;

    private String today() { return LocalDate.now(clock).toString(); }

    private boolean valid(StudentCertification application) {
        return application != null && Integer.valueOf(StudentCertification.APPROVED).equals(application.getStatus())
                && application.getExpiresDate() != null && application.getExpiresDate().compareTo(today()) >= 0;
    }

    @Override
    public int displayStatus(StudentCertification application) {
        if (application == null) return 0;
        return Integer.valueOf(StudentCertification.APPROVED).equals(application.getStatus()) && !valid(application)
                ? StudentCertification.EXPIRED : application.getStatus();
    }

    @Override
    public boolean isStudent(Long userId) {
        return userId != null && valid(dao.latest(userId));
    }

    @Override
    public Map<String, Object> myStatus(Long userId) {
        StudentCertification application = dao.latest(userId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("isStudent", valid(application));
        result.put("status", displayStatus(application));
        // 只展示当前登录会员的申请，审核内部操作人信息不向 App 下发。
        if (application != null) {
            result.put("id", application.getId());
            result.put("realName", application.getRealName());
            result.put("schoolName", application.getSchoolName());
            result.put("graduationDate", application.getGraduationDate());
            result.put("certifiedDate", application.getCertifiedDate());
            result.put("expiresDate", application.getExpiresDate());
            result.put("rejectReason", application.getRejectReason());
            result.put("createTime", application.getCreateTime());
            result.put("reviewedAt", application.getReviewedAt());
        }
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void submit(Long userId, StudentCertification form) {
        if (form == null) throw new RRException("认证资料不能为空");
        form.setRealName(requiredText(form.getRealName(), 50, "姓名"));
        form.setSchoolName(requiredText(form.getSchoolName(), 100, "学校"));
        form.setGraduationDate(validateDate(form.getGraduationDate()));
        if (dao.lockMember(userId) == null) throw new RRException("会员不存在");
        StudentCertification previous = dao.latest(userId);
        if (previous != null && Integer.valueOf(StudentCertification.FROZEN).equals(previous.getStatus())) {
            throw new RRException("学生认证已冻结，请联系工作人员");
        }
        if (previous != null && Integer.valueOf(StudentCertification.BLACKLISTED).equals(previous.getStatus())) {
            throw new RRException("学生认证已被拉黑，暂不能重新申请");
        }
        if (previous != null && Integer.valueOf(StudentCertification.PENDING).equals(previous.getStatus())) {
            throw new RRException("认证正在审核中，请勿重复提交");
        }
        if (valid(previous)) throw new RRException("学生认证仍然有效，无需重复提交");
        storage.validateOwnedPhoto(userId, form.getPhotoKey());
        // 新申请保留历史记录。客户端提交的 id/userId/status/reviewerId 均不用于写库。
        form.setId(null);
        form.setUserId(userId);
        try {
            dao.insert(form);
        } catch (DuplicateKeyException e) {
            // 唯一待审核槽位兜底，数据库引擎或并发时序变化也不会产生第二条待审核申请。
            throw new RRException("认证正在审核中，请勿重复提交");
        }
    }

    @Override
    public StudentCertification detail(Long id) {
        StudentCertification application = id == null ? null : dao.findById(id);
        if (application == null) throw new RRException("认证申请不存在");
        return application;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void review(Long id, boolean approved, String reason, String graduationDate, Long reviewerId) {
        StudentCertification application = lockCurrent(id);
        if (!Integer.valueOf(StudentCertification.PENDING).equals(application.getStatus())) {
            throw new RRException("申请已审核，请刷新列表");
        }
        String verifiedDate = approved ? validateDate(graduationDate) : application.getGraduationDate();
        String rejectReason = approved ? null : requiredText(reason, 500, "驳回原因");
        // 阿里规约：按业务时区的日历年计算，启用认证时不重置该期限。
        LocalDate certifiedDate = LocalDate.now(clock);
        String expiresDate = certifiedDate.plusYears(1).minusDays(1).toString();
        // 只有待审核记录能变更，避免多名审核员覆盖结果；通过时校验审核确认的毕业日期。
        if (dao.review(id, approved ? StudentCertification.APPROVED : StudentCertification.REJECTED,
                rejectReason, reviewerId, verifiedDate, today(),
                approved ? certifiedDate.toString() : null, approved ? expiresDate : null) != 1) {
            throw new RRException("申请状态已变化，请刷新后重试");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void changeStatus(Long id, String action, Long operatorId) {
        StudentCertification application = lockCurrent(id);
        int previous = application.getStatus();
        int next;
        if ("cancel".equals(action) && (previous == StudentCertification.APPROVED
                || previous == StudentCertification.FROZEN || previous == StudentCertification.BLACKLISTED)) {
            next = StudentCertification.CANCELLED;
        } else if ("freeze".equals(action) && previous == StudentCertification.APPROVED && valid(application)) {
            next = StudentCertification.FROZEN;
        } else if ("enable".equals(action) && (previous == StudentCertification.FROZEN
                || previous == StudentCertification.BLACKLISTED)) {
            next = StudentCertification.APPROVED;
        } else if ("blacklist".equals(action) && (previous == StudentCertification.APPROVED
                || previous == StudentCertification.FROZEN)) {
            next = StudentCertification.BLACKLISTED;
        } else {
            throw new RRException("当前认证状态不支持此操作，请刷新列表");
        }
        if (dao.changeStatus(id, previous, next, operatorId) != 1) {
            throw new RRException("认证状态已变化，请刷新后重试");
        }
    }

    private StudentCertification lockCurrent(Long id) {
        StudentCertification application = detail(id);
        if (dao.lockMember(application.getUserId()) == null) throw new RRException("会员不存在");
        StudentCertification current = dao.latest(application.getUserId());
        if (current == null || !current.getId().equals(id)) throw new RRException("请操作会员最新的认证申请");
        return current;
    }

    @Override
    public List<Map<String, Object>> queryList(Map<String, Object> params) {
        params.put("today", today());
        List<Map<String, Object>> list = dao.queryList(params);
        for (Map<String, Object> item : list) item.remove("photoKey");
        return list;
    }

    @Override
    public int queryTotal(Map<String, Object> params) {
        params.put("today", today());
        return dao.queryTotal(params);
    }

    private String requiredText(String text, int maxLength, String field) {
        if (StringUtils.isBlank(text) || text.trim().length() > maxLength) {
            throw new RRException(field + "不能为空且不能超过" + maxLength + "字");
        }
        return text.trim();
    }

    private String validateDate(String value) {
        // 阿里规约：使用 LocalDate 校验日期，时区与业务日期保持一致。
        try {
            LocalDate date = LocalDate.parse(value == null ? "" : value);
            LocalDate now = LocalDate.now(clock);
            if (date.isBefore(now) || date.isAfter(now.plusYears(15))) throw new RRException("毕业日期须在今天至未来15年内");
            return date.toString();
        } catch (DateTimeParseException e) {
            throw new RRException("毕业日期格式应为 yyyy-MM-dd");
        }
    }
}
