package com.dlc.modules.api.schedule;

import com.dlc.modules.api.dao.PtPrivateAppointmentDao;
import com.dlc.modules.api.service.PrivateAppointmentService;
import org.springframework.beans.factory.annotation.Autowired;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** 每分钟处理新预约；逐条事务，失败记录保留原状态供下轮重试。 */
public class PtAppointmentAutomaticTask {
    private static final Logger LOG = LoggerFactory.getLogger(PtAppointmentAutomaticTask.class);
    @Autowired
    private PtPrivateAppointmentDao appointmentDao;
    @Autowired
    private PrivateAppointmentService appointmentService;

    public void processDue() {
        try {
            for (Long id : appointmentDao.queryAutomaticDue()) {
                try {
                    appointmentService.processAutomaticAppointment(id);
                } catch (Exception e) {
                    LOG.error("预约自动处理失败，下一轮重试 id={}", id, e);
                }
            }
        } catch (Exception e) {
            LOG.error("预约自动处理扫描失败", e);
        }
    }
}
