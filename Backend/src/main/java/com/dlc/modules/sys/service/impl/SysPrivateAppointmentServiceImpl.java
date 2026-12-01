package com.dlc.modules.sys.service.impl;

import com.dlc.modules.api.service.CoachApiService;
import com.dlc.modules.api.service.PrivateAppointmentService;
import com.dlc.modules.api.vo.PtAvailableSlotVo;
import com.dlc.modules.api.dao.CoachApiDao;
import com.dlc.common.exception.RRException;
import com.dlc.modules.sys.dao.SysPrivateAppointmentDao;
import com.dlc.modules.sys.service.SysPrivateAppointmentService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * 私教预约记录后台 Service 实现。
 * 落在 sys.service.impl 命中事务切面(REQUIRED);finish/cancel/coachBook 委托 api 侧
 * PrivateAppointmentService(第14步),后者加入同一事务,预约状态机与课时账本联动同事务收口。
 * 注意:委托链路涉及 api 包代码,api 侧改动须重启;本页 sys XML 热刷新免重启。
 */
@Service("sysPrivateAppointmentService")
public class SysPrivateAppointmentServiceImpl implements SysPrivateAppointmentService {

    @Autowired
    private com.dlc.modules.api.service.PrivateTrainingPlanService trainingPlanService;

    @Autowired
    private SysPrivateAppointmentDao sysPrivateAppointmentDao;
    @Autowired
    private PrivateAppointmentService privateAppointmentService;

    @Autowired
    private CoachApiDao coachApiDao;

    @Autowired
    private CoachApiService coachApiService;

    @Override
    public List<Map<String, Object>> queryList(Map<String, Object> params) {
        return sysPrivateAppointmentDao.queryList(params);
    }

    @Override
    public int queryTotal(Map<String, Object> params) {
        return sysPrivateAppointmentDao.queryTotal(params);
    }

    @Override
    public Map<String, Object> queryStat(Map<String, Object> params) {
        return sysPrivateAppointmentDao.queryStat(params);
    }

    @Override
    public Map<String, Object> queryDetail(Long id, String storeIds) {
        Map<String, Object> detail = sysPrivateAppointmentDao.queryDetail(id, storeIds);
        if (detail != null) {
            detail.put("trainingPlan", trainingPlanService.detailForAdmin(id, storeIds));
        }
        return detail;
    }

    @Override
    public boolean existsInScope(Long id, String storeIds) {
        return sysPrivateAppointmentDao.countInScope(id, storeIds) > 0;
    }

    @Override
    public boolean coachInScope(Long coachId, String storeIds) {
        return sysPrivateAppointmentDao.countCoachInScope(coachId, storeIds) > 0;
    }

    @Override
    public List<Map<String, Object>> queryCoachOptions(String keyword, String storeIds) {
        return sysPrivateAppointmentDao.queryCoachOptions(keyword, storeIds);
    }

    @Override
    public List<Map<String, Object>> queryCoaches(Long storeId, String storeIds) {
        return sysPrivateAppointmentDao.queryCoaches(storeId, storeIds);
    }

    @Override
    public List<Map<String, Object>> queryMemberOptions(String keyword, String storeIds, Long coachId) {
        return sysPrivateAppointmentDao.queryMemberOptions(keyword, storeIds, coachId);
    }

    @Override
    public List<Map<String, Object>> queryProductOptions(Long coachId, Long memberId, String storeIds) {
        return sysPrivateAppointmentDao.queryProductOptions(coachId, memberId, storeIds);
    }

    @Override
    public List<Map<String, Object>> queryBookingStores(Long coachId, Long productId, String storeIds) {
        List<Map<String, Object>> result = new ArrayList<>();
        List<String> scope = storeIds == null || storeIds.trim().isEmpty()
                ? null : Arrays.asList(storeIds.replace(" ", "").split(","));
        for (Map<String, Object> store : coachApiDao.queryBookingStores(productId, coachId)) {
            if (scope == null || scope.contains(String.valueOf(store.get("storeId")))) {
                result.add(store);
            }
        }
        return result;
    }

    @Override
    public List<PtAvailableSlotVo> availableSlots(Long productId, Long coachId, Long storeId, String date) {
        return coachApiService.availableSlots(productId, coachId, storeId, date);
    }

    @Override
    public void finish(Long appointmentId, Long operatorId) {
        privateAppointmentService.finishAppointment(appointmentId, operatorId);
    }

    @Override
    public void cancel(Long appointmentId, String cancelReason, Long operatorId) {
        privateAppointmentService.cancelByAdmin(appointmentId, cancelReason, operatorId);
    }

    @Override
    public void updateRemark(Long appointmentId, String remark, Long operatorId, String storeIds) {
        sysPrivateAppointmentDao.updateRemark(appointmentId, remark, operatorId, storeIds);
    }

    @Override
    public Map<String, Object> coachBook(Long coachId, Long memberId, Long productId, Long storeId,
                                         String appointmentDate, String startTime, String endTime, Long operatorId, String storeIds) {
        // 阿里规约：写入前校验实际目标门店，不能只凭教练在任一管辖门店任职放行。
        boolean allowed = false;
        for (Map<String, Object> store : queryBookingStores(coachId, productId, storeIds)) {
            if (String.valueOf(storeId).equals(String.valueOf(store.get("storeId")))) {
                allowed = true;
                break;
            }
        }
        if (!allowed) {
            throw new RRException("所选上课门店不可预约或不在门店权限范围");
        }
        return privateAppointmentService.coachBook(coachId, memberId, productId, storeId,
                appointmentDate, startTime, endTime, operatorId);
    }
}
