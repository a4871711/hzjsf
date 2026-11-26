package com.dlc.modules.sys.service;

import com.dlc.common.utils.PageUtils;
import com.dlc.modules.sys.entity.PtCoachIncomeAdjustmentForm;
import com.dlc.modules.sys.entity.PtSettlementAdjustmentForm;
import com.dlc.modules.sys.entity.PtSettlementRepairForm;
import java.util.List;
import java.util.Map;

/** 私教结算查询、实际应付调整与教练其它收入登记。 */
public interface SysPrivateSettlementService {
    /** 按购买日期筛选订单，汇总这些订单的累计履约和结算金额。 */
    Map<String, Object> summary(Map<String, Object> params, String storeIds);
    /** 固定的报表类型由控制器指定，不接收客户端SQL片段。 */
    PageUtils page(String type, Map<String, Object> params, String storeIds);
    /** 读取有权查看的教练。 */
    List<Map<String, Object>> coachOptions(String keyword, String storeIds);
    /** 调整包月账单实际金额，同时登记差额流水和操作记录。 */
    void adjustActual(PtSettlementAdjustmentForm form, Long operatorId, String storeIds);
    /** 一次登记可包含多种收支，同一requestNo重试不重复入账。 */
    void saveIncomeAdjustment(PtCoachIncomeAdjustmentForm form, Long operatorId, String storeIds);
    /** 查询指定账单的实际金额修改记录。 */
    List<Map<String, Object>> adjustmentHistory(Long id, String storeIds);
    List<Map<String,Object>> repairPreview(Map<String,Object> params,String storeIds);
    Map<String,Object> repair(PtSettlementRepairForm form,Long operatorId,String storeIds);
}
