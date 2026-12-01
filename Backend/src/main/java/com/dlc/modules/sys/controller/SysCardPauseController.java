package com.dlc.modules.sys.controller;

import com.dlc.common.utils.PageUtils;
import com.dlc.common.utils.Query;
import com.dlc.common.utils.R;
import com.dlc.modules.sys.service.SysCardPauseService;
import com.dlc.modules.sys.shiro.ShiroUtils;
import com.dlc.modules.sys.shiro.StoreScopeHelper;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import javax.servlet.http.HttpServletResponse;
import java.util.List;
import java.util.Map;

/**
 * 停卡记录(card_pause_record)后台只读查询。
 * 停卡的申请/恢复/取消在移动端 api 侧,后台仅提供列表给 admin 的 cardPause.vue 用。
 *
 * @date 2026-07-03
 */
@RestController
@RequestMapping("sys/cardPause")
public class SysCardPauseController {

    @Autowired
    private SysCardPauseService sysCardPauseService;

    /**
     * 停卡记录列表。可按 phone / status / startDate / endDate 筛选。
     */
    @RequestMapping("/list")
    @RequiresPermissions("sys:cardPause:list")
    public R list(@RequestParam Map<String, Object> params) {
        applyStoreScope(params);
        Query query = new Query(params);
        List<Map<String, Object>> list = sysCardPauseService.queryList(query);
        int total = sysCardPauseService.queryTotal(query);
        PageUtils pageUtils = new PageUtils(list, total, query.getLimit(), query.getPage());
        // 与 VIP 模块 sibling(SysVipTransferController)及前端 r-table 约定一致,key 用 "pages"
        return R.ok().put("pages", pageUtils);
    }

    /**
     * 导出当前筛选范围内的全部停卡记录，不受页面分页参数限制。
     * 复用列表权限，避免能查看停卡记录的管理员还需要额外配置一套导出权限。
     */
    @RequestMapping("/export")
    @RequiresPermissions("sys:cardPause:list")
    public void export(@RequestParam Map<String, Object> params, HttpServletResponse response) throws Exception {
        applyStoreScope(params);
        params.remove("page");
        params.remove("offset");
        params.remove("limit");
        List<Map<String, Object>> list = sysCardPauseService.queryList(params);
        for (Map<String, Object> item : list) {
            int pauseType = intValue(item.get("pauseType"));
            item.put("pauseTypeText", pauseType == 1 ? "付费" : "免费");
            item.put("amountText", pauseType == 1 && item.get("amount") != null ? item.get("amount") : "");
            item.put("displayStatusText", displayStatusText(intValue(item.get("displayStatus"))));
        }

        String[] titles = {"ID", "会员昵称", "手机号", "会员所属门店", "卡", "类型", "金额(元)",
                "停卡开始", "计划结束时间", "停卡天数", "取消时间", "实际已停天数", "状态", "支付单号", "创建时间"};
        String[] columns = {"pauseId", "nickname", "phone", "memberStoreName", "cardName", "pauseTypeText", "amountText",
                "startTime", "endTime", "pauseDays", "cancelTime", "actualDays", "displayStatusText", "payOrderNo", "createdDate"};
        SysUserController.export(response, list, "会员停卡记录.xls", titles, columns);
    }

    private void applyStoreScope(Map<String, Object> params) {
        Long reqStoreAddrId = StoreScopeHelper.extractStoreAddrId(params, "storeAddrId", "storeAddressId");
        StoreScopeHelper.StoreScope scope = StoreScopeHelper.resolveStoreAddrScope(ShiroUtils.getUserEntity(), reqStoreAddrId);
        params.remove("storeIds");
        params.remove("storeAddrIds");
        params.put("scopeStoreAddrIds", scope.getStoreAddrIdsCsv());
    }

    private static int intValue(Object value) {
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        if (value == null || value.toString().trim().isEmpty()) {
            return -1;
        }
        return Integer.parseInt(value.toString());
    }

    private static String displayStatusText(int status) {
        switch (status) {
            case 10:
                return "待支付";
            case 0:
                return "停卡中";
            case 99:
                return "已结束";
            case 1:
                return "已恢复(历史)";
            case 2:
                return "已取消";
            case 3:
                return "已关闭";
            default:
                return "未知";
        }
    }
}
