package com.dlc.modules.sys.dao;

import com.dlc.modules.sys.entity.SysCoachTradeDetailEntity;
import org.apache.ibatis.annotations.Param;

import java.math.BigDecimal;

/**
 * 教练收支明细
 * 
 * @author wangsheng
 * @email 1524400275@qq.com
 * @date 2018-12-28 10:37:48
 */
public interface SysCoachTradeDetailDao extends BaseDao<SysCoachTradeDetailEntity> {

	/** 汇总一个订单已生成的包月提成净额：收入减去退款/冲减。 */
	BigDecimal sumMonthlyCommissionNet(@Param("coachId") Long coachId,
	                                   @Param("orderNo") String orderNo);
}
