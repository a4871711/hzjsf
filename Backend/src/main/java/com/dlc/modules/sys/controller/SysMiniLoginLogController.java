package com.dlc.modules.sys.controller;

import com.dlc.common.exception.RRException;
import com.dlc.common.utils.ExportExcel;
import com.dlc.common.utils.PageUtils;
import com.dlc.common.utils.Query;
import com.dlc.common.utils.R;
import com.dlc.modules.sys.entity.WxMiniLoginLogEntity;
import com.dlc.modules.sys.service.WxMiniLoginLogService;
import org.apache.commons.lang.StringUtils;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 微信小程序登录日志管理
 */
@Controller
@RequestMapping("/sys/miniLoginLog")
public class SysMiniLoginLogController {

    @Autowired
    private WxMiniLoginLogService wxMiniLoginLogService;

    @ResponseBody
    @RequestMapping("/list")
    @RequiresPermissions("sys:miniLoginLog:list")
    public R list(@RequestParam Map<String, Object> params) {
        Map<String, Object> normalized = normalizeParams(params);
        Query query = new Query(normalized);
        List<WxMiniLoginLogEntity> list = wxMiniLoginLogService.queryList(query);
        int total = wxMiniLoginLogService.queryTotal(query);
        PageUtils pageUtil = new PageUtils(list, total, query.getLimit(), query.getPage());
        return R.ok().put("page", pageUtil);
    }

    /**
     * 按当前筛选条件全量导出微信小程序登录日志为 Excel(.xlsx)
     */
    @RequestMapping("/export")
    @RequiresPermissions("sys:miniLoginLog:list")
    public void export(@RequestParam Map<String, Object> params, HttpServletResponse response) {
        Map<String, Object> exportParams = normalizeExportParams(params);
        List<WxMiniLoginLogEntity> list = wxMiniLoginLogService.queryList(exportParams);
        String[] titles = {"会员ID", "昵称", "手机号", "openId", "登录类型", "登录IP", "登录时间"};
        String fileName = "小程序登录日志_" + new SimpleDateFormat("yyyyMMddHHmmss").format(new Date()) + ".xlsx";
        XSSFWorkbook workbook = ExportExcel.getXSSFWorkbook("小程序登录日志", titles, buildExportValues(list));
        writeWorkbook(response, fileName, workbook);
    }

    static Map<String, Object> normalizeExportParams(Map<String, Object> params) {
        Map<String, Object> normalized = normalizeParams(params);
        normalized.remove("page");
        normalized.remove("limit");
        normalized.remove("offset");
        normalized.remove("sidx");
        normalized.remove("order");
        return normalized;
    }

    static String[][] buildExportValues(List<WxMiniLoginLogEntity> list) {
        if (list == null || list.isEmpty()) {
            return new String[0][7];
        }
        SimpleDateFormat timeFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        String[][] values = new String[list.size()][7];
        for (int i = 0; i < list.size(); i++) {
            WxMiniLoginLogEntity row = list.get(i);
            if (row == null) {
                values[i] = new String[]{"", "", "", "", "", "", ""};
                continue;
            }
            values[i][0] = row.getUserId() == null ? "" : String.valueOf(row.getUserId());
            values[i][1] = StringUtils.defaultString(row.getNickname());
            values[i][2] = StringUtils.defaultString(row.getPhone());
            values[i][3] = StringUtils.defaultString(row.getOpenId());
            values[i][4] = loginTypeText(row.getLoginType());
            values[i][5] = StringUtils.defaultString(row.getIp());
            values[i][6] = row.getLoginTime() == null ? "" : timeFormat.format(row.getLoginTime());
        }
        return values;
    }

    private static String loginTypeText(Integer loginType) {
        if (Integer.valueOf(WxMiniLoginLogEntity.LOGIN_TYPE_FIRST).equals(loginType)) {
            return "首次登录";
        }
        if (Integer.valueOf(WxMiniLoginLogEntity.LOGIN_TYPE_RELOGIN).equals(loginType)) {
            return "重新登录";
        }
        return "";
    }

    private void writeWorkbook(HttpServletResponse response, String fileName, XSSFWorkbook workbook) {
        try {
            String encodedName = URLEncoder.encode(fileName, "UTF-8").replace("+", "%20");
            String legacyName = new String(fileName.getBytes("UTF-8"), "ISO8859-1");
            response.setCharacterEncoding("UTF-8");
            response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
            response.setHeader("Content-Disposition", "attachment; filename=\"" + legacyName
                    + "\"; filename*=UTF-8''" + encodedName);
            try (OutputStream outputStream = response.getOutputStream()) {
                workbook.write(outputStream);
                outputStream.flush();
            }
        } catch (IOException e) {
            throw new RRException("导出小程序登录日志失败");
        } finally {
            try {
                workbook.close();
            } catch (IOException ignored) {
                // 响应流已完成，关闭工作簿失败不覆盖原始导出结果。
            }
        }
    }

    static Map<String, Object> normalizeParams(Map<String, Object> params) {
        Map<String, Object> normalized = new HashMap<String, Object>();
        if (params != null) {
            normalized.putAll(params);
        }
        if (isBlankObject(normalized.get("page"))) {
            normalized.put("page", "1");
        }
        if (isBlankObject(normalized.get("limit"))) {
            normalized.put("limit", "10");
        }
        trimParam(normalized, "phone");
        trimParam(normalized, "nickname");
        trimParam(normalized, "startTime");
        trimParam(normalized, "endTime");

        Object loginTypeObj = normalized.get("loginType");
        if (isBlankObject(loginTypeObj)) {
            normalized.remove("loginType");
        } else {
            try {
                normalized.put("loginType", Integer.parseInt(loginTypeObj.toString().trim()));
            } catch (NumberFormatException e) {
                normalized.remove("loginType");
            }
        }
        return normalized;
    }

    private static boolean isBlankObject(Object val) {
        return val == null || StringUtils.isBlank(val.toString());
    }

    private static void trimParam(Map<String, Object> map, String key) {
        Object val = map.get(key);
        if (val == null) {
            return;
        }
        String trimmed = val.toString().trim();
        if (StringUtils.isEmpty(trimmed)) {
            map.remove(key);
        } else {
            map.put(key, trimmed);
        }
    }
}
