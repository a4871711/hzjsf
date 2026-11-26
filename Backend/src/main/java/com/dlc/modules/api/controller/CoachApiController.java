package com.dlc.modules.api.controller;

import com.dlc.common.utils.R;
import com.dlc.modules.api.entity.PtCoachOption;
import com.dlc.modules.api.service.CoachApiService;
import com.dlc.modules.api.vo.PtAvailableSlotVo;
import org.apache.commons.lang.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 私教教练会员端只读浏览（可匿名访问，无需登录）。
 * 业务校验失败由 service 层抛 RRException，交由全局 RRExceptionHandler 统一转换为 R 返回。
 *
 * @author claude
 */
@RestController
@RequestMapping("/api/coach")
public class CoachApiController extends BaseController {

    @Autowired
    private CoachApiService coachApiService;

    /** 门店私教展示列表；storeId 使用 store_address.storeAddrId。 */
    @RequestMapping("/listByStore")
    public R listByStore(Long storeId, Integer page, Integer limit) {
        return R.reOk(coachApiService.listByStore(storeId, page, limit));
    }

    /** 门店私教只读详情；storeId 用于校验教练确实属于当前门店。 */
    @RequestMapping("/detail")
    public R detail(Long coachId, Long storeId) {
        if (coachId == null || storeId == null) {
            return R.reError("参数不完整");
        }
        return R.reOk(coachApiService.detail(coachId, storeId));
    }

    @RequestMapping("/comments")
    public R comments(Long coachId, Long storeId, Integer page, Integer limit) {
        return R.reOk(coachApiService.comments(coachId, storeId, page, limit));
    }

    /** 商品可选销售人：未配置时返回全部正常启用人员，不使用授课排班过滤。 */
    @RequestMapping("/salesByProduct")
    public R salesByProduct(Long productId) {
        return R.reOk(coachApiService.salesByProduct(productId));
    }

    /** 需求 8.3：某私教商品当前可预约的教练列表 */
    @RequestMapping("/listByProduct")
    public R listByProduct(Long productId, Long storeId) {
        if (productId == null) {
            return R.reError("商品ID不能为空");
        }
        List<PtCoachOption> list = coachApiService.listByProduct(productId, storeId);
        return R.reOk(list);
    }

    /** 需求 5.4：某商品+教练+门店+日期 的可约时段切片 */
    @RequestMapping("/availableSlots")
    public R availableSlots(Long productId, Long coachId, Long storeId, String date) {
        if (productId == null || coachId == null || storeId == null || StringUtils.isBlank(date)) {
            return R.reError("参数不完整");
        }
        List<PtAvailableSlotVo> slots = coachApiService.availableSlots(productId, coachId, storeId, date);
        return R.reOk(slots);
    }
}
