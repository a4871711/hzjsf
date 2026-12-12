package com.dlc.modules.sys.controller;

import com.dlc.common.annotation.SysLog;
import com.dlc.common.exception.RRException;
import com.dlc.common.utils.R;
import com.dlc.modules.sys.entity.StoreOtherIncomeEntity;
import com.dlc.modules.sys.entity.SysUserEntity;
import com.dlc.modules.sys.service.OtherIncomeVoucherStorage;
import com.dlc.modules.sys.service.StoreOtherIncomeService;
import org.apache.commons.lang.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 管理端小程序门店自定义「其他收入(+) / 自定义退费(-)」接口。
 * 包含增删改查、修改日志查询、凭证图片上传与鉴权读取。
 */
@RestController
@RequestMapping("/sys/otherIncome")
public class SysOtherIncomeController extends AbstractController {

    @Autowired
    private StoreOtherIncomeService storeOtherIncomeService;

    @Autowired
    private OtherIncomeVoucherStorage voucherStorage;

    @RequestMapping(value = "/list", method = RequestMethod.GET)
    public R list(@RequestParam(value = "recordType", required = false) Integer recordType,
                  @RequestParam(value = "storeAddrId", required = false) String storeAddrId,
                  @RequestParam(value = "sdate", required = false) String sdate,
                  @RequestParam(value = "edate", required = false) String edate,
                  @RequestParam(value = "keyword", required = false) String keyword,
                  @RequestParam(value = "allTime", required = false) Integer allTime,
                  @RequestParam(value = "page", required = false) Integer page,
                  @RequestParam(value = "limit", required = false) Integer limit) {
        SysUserEntity user = getUser();
        if (user == null) {
            return R.error(401, "未登录");
        }
        Long parsedStoreAddrId = parseOptionalPositiveLong(storeAddrId);
        Map<String, Object> data = storeOtherIncomeService.queryPage(
                user, recordType, parsedStoreAddrId, sdate, edate, keyword, page, limit, Integer.valueOf(1).equals(allTime));
        return R.ok().put("data", data);
    }

    @SysLog("新增门店自定义收支")
    @RequestMapping(value = "/save", method = RequestMethod.POST)
    public R save(@RequestBody Map<String, Object> body) {
        SysUserEntity user = getUser();
        if (user == null) {
            return R.error(401, "未登录");
        }
        StoreOtherIncomeEntity created = storeOtherIncomeService.create(user, body);
        return R.ok().put("data", created);
    }

    @SysLog("修改门店自定义收支")
    @RequestMapping(value = "/update", method = RequestMethod.POST)
    public R update(@RequestBody Map<String, Object> body) {
        SysUserEntity user = getUser();
        if (user == null) {
            return R.error(401, "未登录");
        }
        storeOtherIncomeService.update(user, body);
        return R.ok();
    }

    @SysLog("删除门店自定义收支")
    @RequestMapping(value = "/delete", method = RequestMethod.POST)
    public R delete(@RequestBody Map<String, Object> body) {
        SysUserEntity user = getUser();
        if (user == null) {
            return R.error(401, "未登录");
        }
        Object rawId = body == null ? null : body.get("id");
        Long id = parseOptionalPositiveLong(rawId == null ? null : rawId.toString());
        if (id == null) {
            throw new RRException("缺少记录ID", 400);
        }
        storeOtherIncomeService.delete(user, id);
        return R.ok();
    }

    @RequestMapping(value = "/logs", method = RequestMethod.GET)
    public R logs(@RequestParam(value = "id", required = false) String idStr) {
        SysUserEntity user = getUser();
        if (user == null) {
            return R.error(401, "未登录");
        }
        Long id = parseOptionalPositiveLong(idStr);
        if (id == null) {
            throw new RRException("缺少记录ID", 400);
        }
        List<Map<String, Object>> list = storeOtherIncomeService.queryLogs(user, id);
        return R.ok().put("list", list);
    }

    @RequestMapping(value = "/auditLogs", method = RequestMethod.GET)
    public R auditLogs(@RequestParam(value = "recordType", required = false) Integer recordType,
                       @RequestParam(value = "actionType", required = false) String actionType,
                       @RequestParam(value = "storeAddrId", required = false) String storeAddrId,
                       @RequestParam(value = "sdate", required = false) String sdate,
                       @RequestParam(value = "edate", required = false) String edate,
                       @RequestParam(value = "keyword", required = false) String keyword,
                       @RequestParam(value = "page", required = false) Integer page,
                       @RequestParam(value = "limit", required = false) Integer limit) {
        SysUserEntity user = getUser();
        if (user == null) {
            return R.error(401, "未登录");
        }
        Long parsedStoreAddrId = parseOptionalPositiveLong(storeAddrId);
        Map<String, Object> data = storeOtherIncomeService.queryAuditLogs(
                user, recordType, actionType, parsedStoreAddrId, sdate, edate, keyword, page, limit);
        return R.ok().put("data", data);
    }

    @RequestMapping(value = "/uploadVoucher", method = RequestMethod.POST)
    public R uploadVoucher(@RequestParam("file") MultipartFile file) throws IOException {
        SysUserEntity user = getUser();
        if (user == null) {
            return R.error(401, "未登录");
        }
        String voucherKey = voucherStorage.upload(file);
        Map<String, Object> data = new LinkedHashMap<String, Object>();
        data.put("voucherKey", voucherKey);
        return R.ok().put("data", data);
    }

    @RequestMapping(value = "/voucher", method = RequestMethod.GET)
    public void voucher(@RequestParam("key") String key, HttpServletResponse response) throws IOException {
        SysUserEntity user = getUser();
        if (user == null) {
            response.setStatus(401);
            return;
        }
        voucherStorage.write(key, response);
    }

    private Long parseOptionalPositiveLong(String value) {
        if (StringUtils.isBlank(value)) {
            return null;
        }
        String text = value.trim();
        if ("null".equalsIgnoreCase(text) || "undefined".equalsIgnoreCase(text)) {
            return null;
        }
        try {
            long parsed = Long.parseLong(text);
            if (parsed <= 0L) {
                throw new RRException("参数不合法", 400);
            }
            return parsed;
        } catch (NumberFormatException e) {
            throw new RRException("参数不合法", 400);
        }
    }
}
