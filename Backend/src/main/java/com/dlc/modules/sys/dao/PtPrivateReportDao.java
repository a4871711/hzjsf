package com.dlc.modules.sys.dao;

import com.dlc.modules.sys.vo.PrivateReportDetailVo;
import com.dlc.modules.sys.vo.PrivateReportRowVo;
import com.dlc.modules.sys.vo.PrivateReportSummaryVo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;

/**
 * 私教收入报表 Dao（纯只读聚合查询，无写）。
 * 销售收款与消课提成分开统计，详细口径见 mapper/sys/PtPrivateReportDao.xml。
 * - lesson_count>0 防除零；毛利率 income=0 显示 0。
 *
 * @author claude
 */
@Mapper
@Repository
public interface PtPrivateReportDao {

    /** 报表教练远程搜索候选，受管理员门店范围限制。 */
    List<Map<String, Object>> queryCoachOptions(@Param("keyword") String keyword,
                                                @Param("storeIds") String storeIds);

    /** 销售订单收款汇总。 */
    PrivateReportSummaryVo summary(Map<String, Object> params);

    /** 已完成预约的消课、成本和毛利汇总。 */
    PrivateReportSummaryVo lessonSummary(Map<String, Object> params);

    /** 门店分组报表。 */
    List<PrivateReportRowVo> storeReport(Map<String, Object> params);

    int storeReportTotal(Map<String, Object> params);

    /** 教练分组报表。 */
    List<PrivateReportRowVo> coachReport(Map<String, Object> params);

    int coachReportTotal(Map<String, Object> params);

    /** 课程分组报表。 */
    List<PrivateReportRowVo> courseReport(Map<String, Object> params);

    int courseReportTotal(Map<String, Object> params);

    /** 销售订单收款明细（一行=一笔有效购买订单）。 */
    List<PrivateReportDetailVo> detailReport(Map<String, Object> params);

    int detailReportTotal(Map<String, Object> params);

    /** 异常数据列表（缺门店/缺教练/未配课时费/课时非法）。 */
    List<Map<String, Object>> abnormalList(Map<String, Object> params);

    int abnormalListTotal(Map<String, Object> params);
}
