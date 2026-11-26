package com.dlc.modules.sys.controller;

import com.dlc.common.exception.RRException;
import com.dlc.common.annotation.SysLog;
import com.dlc.common.utils.PageUtils;
import com.dlc.common.utils.Query;
import com.dlc.common.utils.R;
import com.dlc.modules.api.entity.StudentCertification;
import com.dlc.modules.api.service.StudentCertificateStorage;
import com.dlc.modules.api.service.StudentCertificationService;
import com.dlc.modules.sys.entity.StudentCertificationStatusForm;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/** 学生身份全平台通用，审核属于拥有明确认证权限的运营人员。 */
@RestController
@RequestMapping("/sys/studentCertification")
public class SysStudentCertificationController extends AbstractController {
    @Autowired private StudentCertificationService service;
    @Autowired private StudentCertificateStorage storage;

    @RequestMapping("/list")
    @RequiresPermissions("sys:studentCertification:list")
    public R list(@RequestParam Map<String, Object> params) {
        int page = positiveInteger(params.get("page"), 1);
        int limit = Math.min(positiveInteger(params.get("limit"), 10), 100);
        params.put("page", Math.min(page, 1000000));
        params.put("limit", limit);
        String status = params.get("status") == null ? "" : params.get("status").toString();
        if (!status.isEmpty() && !status.matches("[1-7]")) throw new RRException("认证状态不合法");
        Query query = new Query(params);
        List<Map<String, Object>> list = service.queryList(query);
        return R.ok().put("page", new PageUtils(list, service.queryTotal(query), query.getLimit(), query.getPage()));
    }

    @RequestMapping("/info/{id}")
    @RequiresPermissions("sys:studentCertification:info")
    public R info(@PathVariable("id") Long id) {
        StudentCertification application = service.detail(id);
        // 照片通过单独授权接口读取，不返回内部存储路径。
        application.setPhotoKey(null);
        return R.ok().put("application", application).put("displayStatus", service.displayStatus(application));
    }

    @RequestMapping(value = "/photo/{id}", method = RequestMethod.GET)
    @RequiresPermissions("sys:studentCertification:info")
    public void photo(@PathVariable("id") Long id, HttpServletResponse response) throws IOException {
        storage.write(service.detail(id).getPhotoKey(), response);
    }

    @RequestMapping(value = "/review", method = RequestMethod.POST)
    @RequiresPermissions("sys:studentCertification:review")
    public R review(@RequestBody StudentCertification form) {
        if (form == null || form.getStatus() == null
                || (form.getStatus() != StudentCertification.APPROVED && form.getStatus() != StudentCertification.REJECTED)) {
            throw new RRException("请选择审核通过或驳回");
        }
        service.review(form.getId(), form.getStatus() == StudentCertification.APPROVED,
                form.getRejectReason(), form.getGraduationDate(), getUserId());
        return R.ok();
    }

    @SysLog("变更学生认证状态")
    @RequestMapping(value = "/changeStatus", method = RequestMethod.POST)
    @RequiresPermissions("sys:studentCertification:manage")
    public R changeStatus(@RequestBody StudentCertificationStatusForm form) {
        service.changeStatus(form.getId(), form.getAction(), getUserId());
        return R.ok();
    }

    private int positiveInteger(Object value, int fallback) {
        try { return value == null ? fallback : Math.max(1, Integer.parseInt(value.toString())); }
        catch (NumberFormatException e) { throw new RRException("分页参数不合法"); }
    }
}
