package com.dlc.modules.sys.service;

import com.dlc.common.utils.PageUtils;
import com.dlc.modules.sys.vo.PrivateReportSummaryVo;

import java.util.List;
import java.util.Map;

/**
 * 私教收入报表 Service（纯只读聚合查询）。
 * 销售收款按订单购买时间和购买门店统计；消课与提成按预约完成时间统计。
 * beginDate/endDate 必填，门店隔离由 Controller 传入 store_address 主键集合。
 *
 * @author claude
 */
public interface SysPrivateReportService {

    /** 按绑定手机号、教练姓名或 ID 查询报表教练候选。 */
    List<Map<String, Object>> queryCoachOptions(String keyword, String storeIds);

    /** 销售收款与消课提成概览。 */
    PrivateReportSummaryVo summary(Map<String, Object> params);

    /** 购买门店销售收入报表（分页）。 */
    PageUtils storeReport(Map<String, Object> params);

    /** 教练分组报表（分页）。 */
    PageUtils coachReport(Map<String, Object> params);

    /** 课程分组报表（分页）。 */
    PageUtils courseReport(Map<String, Object> params);

    /** 销售订单收款明细（分页）。 */
    PageUtils detailReport(Map<String, Object> params);

    /** 异常数据列表（分页）。 */
    PageUtils abnormalList(Map<String, Object> params);
}
