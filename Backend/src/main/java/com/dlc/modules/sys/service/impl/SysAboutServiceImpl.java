package com.dlc.modules.sys.service.impl;

import com.dlc.modules.sys.dao.SysAboutDao;
import com.dlc.common.exception.RRException;
import com.dlc.modules.sys.entity.SysAboutEntity;
import com.dlc.modules.sys.service.SysAboutService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
@Service
public class SysAboutServiceImpl implements SysAboutService {
    @Autowired
    private SysAboutDao sysAboutDao;

    @Override
    public SysAboutEntity queryAppointmentQrRule() {
        SysAboutEntity rule = sysAboutDao.queryAppointmentQrRule();
        if (rule == null) {
            throw new RRException("预约开门配置缺失，请先在系统配置中建立基础设置");
        }
        return rule;
    }

    @Override
    public void updateAppointmentQrRule(Integer appointmentQrEnabled) {
        if (!Integer.valueOf(0).equals(appointmentQrEnabled) && !Integer.valueOf(1).equals(appointmentQrEnabled)) {
            throw new RRException("预约开门规则只允许关闭或开启");
        }
        SysAboutEntity rule = queryAppointmentQrRule();
        // 与开门接口读取同一条全局配置；只更新规则字段，避免覆盖同时调整的其它系统设置。
        if (sysAboutDao.updateAppointmentQrRule(rule.getId(), appointmentQrEnabled) != 1) {
            throw new RRException("预约开门规则保存失败，请刷新后重试");
        }
    }

    @Override
    public SysAboutEntity queryObject(Long id) {
        return sysAboutDao.queryObject(id);
    }

    @Override
    public List<SysAboutEntity> queryList(Map<String, Object> map) {
        return sysAboutDao.queryList(map);
    }

    @Override
    public int queryTotal(Map<String, Object> map) {
        return sysAboutDao.queryTotal(map);
    }

    @Override
    public void save(SysAboutEntity entity) {
        sysAboutDao.save(entity);
    }

    @Override
    public void update(SysAboutEntity entity) {
        sysAboutDao.update(entity);
    }

    @Override
    public void delete(Long id) {
        sysAboutDao.delete(id);
    }

    @Override
    public void deleteBatch(Long[] ids) {
        sysAboutDao.deleteBatch(ids);
    }
}
