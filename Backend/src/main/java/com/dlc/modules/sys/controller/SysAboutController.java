package com.dlc.modules.sys.controller;

import com.dlc.common.utils.PageUtils;
import com.dlc.common.utils.Query;
import com.dlc.common.utils.R;
import com.dlc.common.exception.RRException;
import com.dlc.common.validator.ValidatorUtils;
import com.dlc.modules.sys.entity.SysAboutEntity;
import com.dlc.modules.sys.service.SysAboutService;
import org.apache.commons.lang.StringUtils;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/sys/about")
public class SysAboutController {
    @Autowired
    private SysAboutService sysAboutService;

    /** 预约管理页读取开门规则，沿用系统配置查看权限。 */
    @RequestMapping(value = "/appointmentQrRule", method = RequestMethod.GET)
    @RequiresPermissions("sys:about:info")
    public R appointmentQrRule() {
        SysAboutEntity rule = sysAboutService.queryAppointmentQrRule();
        Map<String, Object> data = new HashMap<String, Object>();
        data.put("id", rule.getId());
        data.put("appointmentQrEnabled", rule.getAppointmentQrEnabled());
        return R.ok().put("data", data);
    }

    /** 只允许更新开关，不接收其它配置字段或由前端指定配置行。 */
    @RequestMapping(value = "/appointmentQrRule", method = RequestMethod.POST)
    @RequiresPermissions("sys:about:update")
    public R updateAppointmentQrRule(@RequestBody SysAboutEntity form) {
        sysAboutService.updateAppointmentQrRule(form == null ? null : form.getAppointmentQrEnabled());
        return R.ok();
    }


    /**
     * 列表
     */
    @RequestMapping("/list")
    @RequiresPermissions("sys:about:list")
    public R list(@RequestParam Map<String, Object> params) {
        Query query = new Query(params);
        List<SysAboutEntity> entityList = sysAboutService.queryList(query);
        int total = sysAboutService.queryTotal(query);
        PageUtils pageUtils=new PageUtils(entityList,total,query.getLimit(),query.getPage());
        return R.ok().put("pages", pageUtils);
    }


    /**
     * 信息
     */
    @RequestMapping("/info/{id}")
    @RequiresPermissions("sys:about:info")
    public R info(@PathVariable("id") Long id) {
        SysAboutEntity entity = sysAboutService.queryObject(id);
        return R.ok().put("entity", entity);
    }

    /**
     * 保存
     */
    @RequestMapping("/save")
    @RequiresPermissions("sys:about:save")
    public R save(@RequestBody SysAboutEntity entity) {
        entity.setCreateTime(new Date());
        //非空验证
        ValidatorUtils.validateEntity(entity);
        validateAppointmentQrEnabled(entity.getAppointmentQrEnabled());

        sysAboutService.save(entity);
        return R.ok();
    }

    /**
     * 修改
     */
    @RequestMapping("/update")
    @RequiresPermissions("sys:about:update")
    public R update(@RequestBody SysAboutEntity entity) {
        ValidatorUtils.validateEntity(entity);
        validateAppointmentQrEnabled(entity.getAppointmentQrEnabled());
        sysAboutService.update(entity);//全部更新
        return R.ok();
    }

    /**
     * 删除
     */
    @RequestMapping("/delete")
    @RequiresPermissions("sys:about:delete")
    public R delete(@RequestBody Long[] ids) {
        sysAboutService.deleteBatch(ids);
        return R.ok();
    }

    private void validateAppointmentQrEnabled(Integer value) {
        if (!Integer.valueOf(0).equals(value) && !Integer.valueOf(1).equals(value)) {
            throw new RRException("无会籍卡预约开门码规则非法，只允许0关闭或1开启");
        }
    }
}
