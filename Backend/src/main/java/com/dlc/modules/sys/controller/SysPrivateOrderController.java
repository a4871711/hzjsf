package com.dlc.modules.sys.controller;

import com.dlc.common.exception.RRException;
import com.dlc.common.utils.ExportExcel;
import com.dlc.common.utils.PageUtils;
import com.dlc.common.utils.Query;
import com.dlc.common.utils.R;
import com.dlc.modules.sys.service.SysPrivateOrderService;
import com.dlc.modules.sys.shiro.ShiroUtils;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * 私教购买记录后台接口。支持列表、详情、退款、手工建单和关联数据永久删除。
 * 门店隔离统一使用 store_address.storeAddrId；越权操作不暴露其他门店单据。
 *
 * @author claude
 */
@RestController
@RequestMapping("/sys/privateOrder")
public class SysPrivateOrderController extends AbstractController {

    @Autowired
    private SysPrivateOrderService sysPrivateOrderService;

    @RequestMapping("/sharedAccount")
    @RequiresPermissions("sys:privateOrder:save")
    public R sharedAccount(@RequestBody Map<String, Object> params) {
        Object id = params.get("orderId");
        if (id == null) return R.error("缺少订单ID");
        sysPrivateOrderService.addSharedAccount(Long.valueOf(id.toString()),
                params.get("account") == null ? null : params.get("account").toString().trim(),
                getUserId(), ShiroUtils.getUserEntity().getStoreAddrIds());
        return R.ok();
    }

    @RequestMapping("/removeSharedAccount")
    @RequiresPermissions("sys:privateOrder:save")
    public R removeSharedAccount(@RequestBody Map<String, Object> params) {
        Object orderId = params.get("orderId");
        Object memberId = params.get("memberId");
        if (orderId == null || memberId == null) return R.error("缺少订单ID或会员ID");
        sysPrivateOrderService.removeSharedAccount(Long.valueOf(orderId.toString()), Long.valueOf(memberId.toString()),
                ShiroUtils.getUserEntity().getStoreAddrIds());
        return R.ok();
    }

    @RequestMapping("/list")
    @RequiresPermissions("sys:privateOrder:list")
    public R list(@RequestParam Map<String, Object> params) {
        // 门店数据隔离:非超管按所属门店过滤(超管 storeIds 为空则不过滤)
        params.put("storeIds", ShiroUtils.getUserEntity().getStoreAddrIds());
        Query query = new Query(params);
        List<Map<String, Object>> list = sysPrivateOrderService.queryList(query);
        int total = sysPrivateOrderService.queryTotal(query);
        Map<String, Object> stats = sysPrivateOrderService.queryStats(query);
        PageUtils pageUtil = new PageUtils(list, total, query.getLimit(), query.getPage());
        return R.ok().put("page", pageUtil).put("stats", stats);
    }

    /**
     * 按当前筛选条件导出全部购买记录，导出范围与列表接口保持一致。
     * 这里移除分页参数后复用同一套 Mapper 筛选，避免只导出当前页或绕过门店权限。
     */
    @RequestMapping("/export")
    @RequiresPermissions("sys:privateOrder:list")
    public void export(@RequestParam Map<String, Object> params, HttpServletResponse response) {
        params.put("storeIds", ShiroUtils.getUserEntity().getStoreAddrIds());
        prepareExportParams(params);

        List<Map<String, Object>> list = sysPrivateOrderService.queryList(params);
        String[] titles = {"订单编号", "会员姓名", "手机号", "购买商品", "商品类型", "服务类型", "购买门店",
                "营销活动", "支付方式", "原价", "优惠合计", "应付金额", "本次实付", "结算金额", "整单累计退款",
                "课时(剩余/总)", "到期时间", "订单状态", "订单创建时间", "购买时间", "支付时间", "结清时间", "退款时间", "订单来源", "销售人", "备注", "是否分期", "支付单号"};
        String fileName = "私教购买记录_" + new SimpleDateFormat("yyyyMMddHHmmss").format(new Date()) + ".xlsx";
        XSSFWorkbook workbook = ExportExcel.getXSSFWorkbook("购买记录", titles, buildExportValues(list));
        writeWorkbook(response, fileName, workbook);
    }

    static void prepareExportParams(Map<String, Object> params) {
        params.remove("page");
        params.remove("limit");
        params.remove("offset");
        params.remove("sidx");
        params.remove("order");
    }

    static String[][] buildExportValues(List<Map<String, Object>> list) {
        String[][] values = new String[list.size()][28];
        for (int i = 0; i < list.size(); i++) {
            Map<String, Object> row = list.get(i);
            values[i][0] = valueOf(row.get("orderNo"));
            values[i][1] = valueOf(row.get("memberName"));
            values[i][2] = valueOf(row.get("memberMobile"));
            values[i][3] = valueOf(row.get("productName"));
            values[i][4] = valueOf(row.get("productTypeName"));
            values[i][5] = serviceTypeText(row.get("serviceType"));
            values[i][6] = valueOf(row.get("storeName"));
            values[i][7] = marketingText(row.get("marketingType"));
            values[i][8] = payMethodText(row.get("payMethod"));
            values[i][9] = valueOf(row.get("originalAmount"));
            values[i][10] = valueOf(row.get("discountAmount"));
            values[i][11] = valueOf(row.get("payableAmount"));
            values[i][12] = valueOf(row.get("recordPaidAmount"));
            values[i][13] = valueOf(row.get("settlementAmount") != null ? row.get("settlementAmount") : row.get("paidAmount"));
            values[i][14] = valueOf(row.get("refundAmount"));
            values[i][15] = lessonsText(row);
            values[i][16] = valueOf(row.get("expireAt"));
            values[i][17] = orderStatusText(row.get("orderStatus"));
            values[i][18] = valueOf(row.get("createdAt"));
            values[i][19] = valueOf(row.get("recordPurchasedAt"));
            values[i][20] = valueOf(row.get("recordPaidAt"));
            values[i][21] = valueOf(row.get("settledAt"));
            values[i][22] = valueOf(row.get("refundAt"));
            values[i][23] = valueOf(row.get("sourceName"));
            values[i][24] = valueOf(row.get("salesCoachName"));
            values[i][25] = valueOf(row.get("remark"));
            Integer period = integerValue(row.get("installmentPeriod"));
            values[i][26] = period == null ? "否" : "第" + period + "期";
            values[i][27] = valueOf(row.get("paymentOrderNo"));
        }
        return values;
    }

    private static String lessonsText(Map<String, Object> row) {
        if (row.get("benefitId") == null) {
            return "";
        }
        return valueOf(row.get("remainingLessons")) + "/" + valueOf(row.get("totalLessons"));
    }

    private static String serviceTypeText(Object value) {
        Integer code = integerValue(value);
        if (Integer.valueOf(1).equals(code)) {
            return "一对一";
        }
        if (Integer.valueOf(2).equals(code)) {
            return "一对多";
        }
        return "";
    }

    private static String marketingText(Object value) {
        Integer code = integerValue(value);
        if (Integer.valueOf(0).equals(code)) {
            return "普通";
        }
        if (Integer.valueOf(1).equals(code)) {
            return "拼团";
        }
        if (Integer.valueOf(2).equals(code)) {
            return "秒杀";
        }
        return "";
    }

    private static String payMethodText(Object value) {
        Integer code = integerValue(value);
        if (Integer.valueOf(1).equals(code)) {
            return "微信";
        }
        if (Integer.valueOf(2).equals(code)) {
            return "支付宝";
        }
        if (Integer.valueOf(3).equals(code)) {
            return "储值";
        }
        if (Integer.valueOf(4).equals(code)) {
            return "微信";
        }
        if (Integer.valueOf(12).equals(code)) return "支付宝";
        if (Integer.valueOf(15).equals(code)) return "POS";
        if (Integer.valueOf(16).equals(code)) return "现金";
        if (Integer.valueOf(17).equals(code)) return "门店二维码";
        if (Integer.valueOf(9).equals(code)) {
            return "其他";
        }
        return "";
    }

    private static String orderStatusText(Object value) {
        Integer code = integerValue(value);
        if (Integer.valueOf(0).equals(code)) {
            return "待支付";
        }
        if (Integer.valueOf(1).equals(code)) {
            return "首付已付";
        }
        if (Integer.valueOf(2).equals(code)) {
            return "已结清";
        }
        if (Integer.valueOf(3).equals(code)) {
            return "已取消";
        }
        if (Integer.valueOf(4).equals(code)) {
            return "已退款";
        }
        return "";
    }

    private static Integer integerValue(Object value) {
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        if (value == null || value.toString().trim().isEmpty()) {
            return null;
        }
        try {
            return Integer.valueOf(value.toString());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String valueOf(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    @RequestMapping("/info/{id}")
    @RequiresPermissions("sys:privateOrder:info")
    public R info(@PathVariable("id") Long id) {
        Map<String, Object> entity = sysPrivateOrderService.queryDetail(id,
                ShiroUtils.getUserEntity().getStoreAddrIds());
        if (entity == null) {
            // 不存在或不在管辖门店范围:统一 404,不区分两种情况
            return R.error(404, "订单不存在");
        }
        return R.ok().put("entity", entity);
    }

    /** 后台建单会员候选：必须输入姓名、手机号或ID，避免一次返回全部会员。 */
    @RequestMapping("/memberOptions")
    @RequiresPermissions("sys:privateOrder:save")
    public R memberOptions(@RequestParam(value = "keyword", required = false) String keyword) {
        String value = trim(keyword);
        if (value == null) {
            return R.ok().put("list", java.util.Collections.emptyList());
        }
        return R.ok().put("list", sysPrivateOrderService.queryMemberOptions(
                value, ShiroUtils.getUserEntity().getStoreAddrIds()));
    }

    /** 后台建单商品候选：按所选购买门店校验商品适用范围。 */
    @RequestMapping("/productOptions")
    @RequiresPermissions("sys:privateOrder:save")
    public R productOptions(@RequestParam("storeId") Long storeId,
                            @RequestParam(value = "keyword", required = false) String keyword) {
        return R.ok().put("list", sysPrivateOrderService.queryProductOptions(
                trim(keyword), storeId, ShiroUtils.getUserEntity().getStoreAddrIds()));
    }

    /** 后台建单销售教练候选：只返回商品、门店均匹配的正常教练。 */
    @RequestMapping("/coachOptions")
    @RequiresPermissions("sys:privateOrder:save")
    public R coachOptions(@RequestParam("productId") Long productId,
                          @RequestParam("storeId") Long storeId,
                          @RequestParam(value = "keyword", required = false) String keyword) {
        return R.ok().put("list", sysPrivateOrderService.queryCoachOptions(
                trim(keyword), productId, storeId, ShiroUtils.getUserEntity().getStoreAddrIds()));
    }

    /** 后台手工新增已结清购买记录，并同步创建本地权益与交易关联数据。 */
    @RequestMapping("/save")
    @RequiresPermissions("sys:privateOrder:save")
    public R save(@RequestBody Map<String, Object> params) {
        String orderNo = sysPrivateOrderService.createManual(params, getUserId(),
                ShiroUtils.getUserEntity().getStoreAddrIds());
        return R.ok().put("orderNo", orderNo);
    }

    /** 复用订单删除管理权限，仅修改会员端可见性。 */
    @RequestMapping("/clientVisibility")
    @RequiresPermissions("sys:privateOrder:delete")
    public R clientVisibility(@RequestBody Map<String, Object> params) {
        Long orderId = parseLong(params.get("orderId"));
        Object hidden = params.get("clientHidden");
        String value = hidden == null ? "" : hidden.toString();
        if (!"0".equals(value) && !"1".equals(value)) {
            return R.error("显示状态只能为0或1");
        }
        sysPrivateOrderService.setClientHidden(orderId, Integer.valueOf(value), getUserId(),
                ShiroUtils.getUserEntity().getStoreAddrIds());
        return R.ok();
    }

    /** 购买记录作为业务凭证永久保留，旧客户端调用删除接口也统一拒绝。 */
    @RequestMapping("/delete")
    @RequiresPermissions("sys:privateOrder:delete")
    public R delete(@RequestBody Map<String, Object> params) {
        return R.error("购买记录不允许删除，请使用隐藏功能");
    }

    /** 保存或清空备注，沿用后台建单的写入权限。 */
    @RequestMapping(value = "/remark", method = org.springframework.web.bind.annotation.RequestMethod.POST)
    @RequiresPermissions("sys:privateOrder:save")
    public R updateRemark(@RequestBody Map<String, Object> params) {
        if (!params.containsKey("remark")) {
            return R.error("缺少参数:remark");
        }
        Long orderId = parseLong(params.get("orderId"));
        String remark = params.get("remark") == null ? null : params.get("remark").toString();
        sysPrivateOrderService.updateRemark(orderId, remark, getUserId(),
                ShiroUtils.getUserEntity().getStoreAddrIds());
        return R.ok();
    }

    /** 修改订单结算金额：仅开放给具有管理权限的人员，允许大于或小于商品售卖金额。 */
    @RequestMapping(value = "/settlementAmount", method = org.springframework.web.bind.annotation.RequestMethod.POST)
    @RequiresPermissions("sys:privateOrder:editSettlementAmount")
    public R updateSettlementAmount(@RequestBody Map<String, Object> params) {
        Long orderId = parseLong(params.get("orderId"));
        Object amountObj = params.get("settlementAmount");
        if (orderId == null || amountObj == null || amountObj.toString().trim().isEmpty()) {
            return R.error("缺少参数:orderId/settlementAmount");
        }
        BigDecimal settlementAmount;
        try {
            settlementAmount = new BigDecimal(amountObj.toString().trim());
        } catch (NumberFormatException e) {
            return R.error("结算金额格式不正确");
        }
        sysPrivateOrderService.updateSettlementAmount(orderId, settlementAmount, getUserId(),
                ShiroUtils.getUserEntity().getStoreAddrIds());
        return R.ok();
    }

    /**
     * 人工退款登记:{orderId, refundAmount, remark?}。
     * 只保存本地记录，不调用第三方退款接口，也不冲减权益课时。
     */
    @RequestMapping("/refund")
    @RequiresPermissions("sys:privateOrder:refund")
    public R refund(@RequestBody Map<String, Object> params) {
        Long orderId = parseLong(params.get("orderId"));
        Object amountObj = params.get("refundAmount");
        if (orderId == null || amountObj == null || amountObj.toString().trim().isEmpty()) {
            return R.error("缺少参数:orderId/refundAmount");
        }
        BigDecimal refundAmount;
        try {
            refundAmount = new BigDecimal(amountObj.toString().trim());
        } catch (NumberFormatException e) {
            return R.error("退款登记金额格式不正确");
        }
        String remark = params.get("remark") == null ? null : params.get("remark").toString();
        sysPrivateOrderService.recordRefund(orderId, refundAmount, remark, getUserId(),
                ShiroUtils.getUserEntity().getStoreAddrIds());
        return R.ok();
    }

    private static String trim(String value) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        return value.trim();
    }

    private static Long parseLong(Object value) {
        if (value == null || value.toString().trim().isEmpty()) {
            return null;
        }
        try {
            long result = Long.parseLong(value.toString().trim());
            return result > 0 ? result : null;
        } catch (NumberFormatException e) {
            return null;
        }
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
            throw new RRException("导出私教购买记录失败");
        } finally {
            try {
                workbook.close();
            } catch (IOException ignored) {
                // 响应流已完成，关闭工作簿失败不覆盖原始导出结果。
            }
        }
    }
}
