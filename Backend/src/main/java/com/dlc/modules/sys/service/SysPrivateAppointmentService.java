package com.dlc.modules.sys.service;

import com.dlc.modules.api.vo.PtAvailableSlotVo;

import java.util.List;
import java.util.Map;

/**
 * 私教预约记录后台 Service(第15步):只读列表/详情/统计卡 +
 * finish/cancel/coachBook 三个动作委托 api 侧 PrivateAppointmentService(第14步三态机),
 * 后台备注由 sys 侧按门店权限直接维护。
 *
 * @author claude
 */
public interface SysPrivateAppointmentService {

    List<Map<String, Object>> queryList(Map<String, Object> params);

    int queryTotal(Map<String, Object> params);

    /** 顶部统计卡:待上课/已完成/已取消/爽约(随 list 一并返回) */
    Map<String, Object> queryStat(Map<String, Object> params);

    /** 详情;查不到或不在 storeIds 门店范围返回 null(controller 按 404 处理) */
    Map<String, Object> queryDetail(Long id, String storeIds);

    /** 门店范围内判存(finish/cancel 前越权校验) */
    boolean existsInScope(Long id, String storeIds);

    /** 教练在管辖门店范围内判存(coachBook 前越权校验) */
    boolean coachInScope(Long coachId, String storeIds);

    /** 代预约教练远程搜索候选 */
    List<Map<String, Object>> queryCoachOptions(String keyword, String storeIds);

    /** 管理员权限范围内（及可选门店下）的启用教练列表 */
    List<Map<String, Object>> queryCoaches(Long storeId, String storeIds);

    /** 代预约会员远程搜索候选，按可用权益和管理员可操作的上课门店筛选 */
    List<Map<String, Object>> queryMemberOptions(String keyword, String storeIds, Long coachId);

    /** 代预约商品候选;memberId 非空时只返回会员有可用权益的商品 */
    List<Map<String, Object>> queryProductOptions(Long coachId, Long memberId, String storeIds);

    /** 教练与商品可预约且管理员有权限的上课门店。 */
    List<Map<String, Object>> queryBookingStores(Long coachId, Long productId, String storeIds);

    /** 查询指定教练/商品/门店/日期的可约时段列表 */
    List<PtAvailableSlotVo> availableSlots(Long productId, Long coachId, Long storeId, String date);

    /** 完成核销:委托第14步 finishAppointment(条件 UPDATE 1→3 幂等 + 账本 finish) */
    void finish(Long appointmentId, Long operatorId);

    /** 后台取消(不受免费取消时间窗限制):委托第14步 cancelByAdmin(1→2 幂等 + 解冻) */
    void cancel(Long appointmentId, String cancelReason, Long operatorId);

    /** 保存或清空后台预约备注;storeIds 用于把门店数据权限收口到 UPDATE SQL。 */
    void updateRemark(Long appointmentId, String remark, Long operatorId, String storeIds);

    /**
     * 教练代约:校验所选上课门店的权限，再委托公共预约流程。
     * @return {appointmentId, appointmentNo}
     */
    Map<String, Object> coachBook(Long coachId, Long memberId, Long productId, Long storeId,
                                  String appointmentDate, String startTime, String endTime, Long operatorId, String storeIds);
}
