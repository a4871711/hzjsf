package com.dlc.modules.api.schedule;

import com.dlc.modules.api.dao.PtMemberPrivateBenefitDao;
import com.dlc.modules.api.service.MonthlyCommissionSettlementService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;

/**
 * 私教权益到期扫描任务(第16步,详细实现文档交易域 §7)。
 * 每天 1:10 扫 pt_member_private_benefit:status=1 且 expire_at<now 且 frozen_lessons=0 → 置 3已过期。
 * frozen=0 条件天然跳过有进行中预约的权益(冻结课时待预约 finish/cancel 解冻后由下轮收口),
 * 候选权益逐条进入业务事务：置已过期与包月提成最终结算必须同时成功或同时回滚。
 * 注册在 spring-mvc.xml(手动 bean + task:scheduled,cron 0 10 1 * * ?,错开 0/1/2/8 整点既有任务),
 * 仿 UpdateOrderStatusTask。改本类或 api Mapper XML 须重启 Tomcat 生效。
 */
public class PtBenefitExpireTask {

    private Logger log = LoggerFactory.getLogger(getClass());

    @Autowired
    private com.dlc.modules.api.service.PrivateSettlementService privateSettlementService;

    @Autowired
    private PtMemberPrivateBenefitDao ptMemberPrivateBenefitDao;
    @Autowired
    private MonthlyCommissionSettlementService monthlyCommissionSettlementService;

    public void expireBenefit() {
        log.info("私教权益到期扫描 start...");
        for (Long benefitId : privateSettlementService.dueBenefitIds()) {
            try { privateSettlementService.settleDue(benefitId); }
            catch (Exception ex) { log.error("私教周期结算失败，将在下次扫描重试 benefitId=" + benefitId, ex); }
        }
        List<Long> benefitIds = ptMemberPrivateBenefitDao.queryExpirableIds(1000);
        int rows = 0;
        for (Long benefitId : benefitIds) {
            try {
                if (monthlyCommissionSettlementService.expireAndSettle(benefitId)) {
                    rows++;
                }
            } catch (Exception e) {
                // 单条失败不阻塞其他权益；该权益状态会回滚，下一次定时任务可以继续重试。
                log.error("私教权益到期结算异常 benefitId=" + benefitId, e);
            }
        }
        log.info("私教权益到期扫描:置已过期并完成应结提成 " + rows + " 条");
        log.info("私教权益到期扫描 end...");
    }
}
