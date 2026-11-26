package com.dlc.modules.api.schedule;

import com.dlc.modules.sys.service.SysMemberBenefitService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;

/** 请假时间每分钟扫描；由独立 Service 代理开启单条事务，失败留待下轮重试。 */
public class PtBenefitPauseTask {
    private static final Logger LOG = LoggerFactory.getLogger(PtBenefitPauseTask.class);
    @Autowired
    private SysMemberBenefitService sysMemberBenefitService;

    public void processDue() {
        try {
            for (Long id : sysMemberBenefitService.queryDuePauseIds()) {
                try {
                    sysMemberBenefitService.processDuePause(id);
                } catch (RuntimeException ex) {
                    LOG.error("私教权益定时请假处理失败，将重试 benefitId=" + id, ex);
                }
            }
        } catch (RuntimeException ex) {
            LOG.error("私教权益定时请假扫描失败，将重试", ex);
        }
    }
}
