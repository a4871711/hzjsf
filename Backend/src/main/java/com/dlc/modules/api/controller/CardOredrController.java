package com.dlc.modules.api.controller;

import com.dlc.common.exception.RRException;
import com.dlc.common.utils.CodeAndMsg;
import com.dlc.common.utils.CommonUtil;
import com.dlc.common.utils.ConfigConstant;
import com.dlc.common.utils.PageUtils;
import com.dlc.common.utils.Query;
import com.dlc.common.utils.R;
import com.dlc.modules.api.dao.CouponMapper;
import com.dlc.modules.api.dao.DeviceMapper;
import com.dlc.modules.api.dao.FitCardMapper;
import com.dlc.modules.api.entity.Coupon;
import com.dlc.modules.api.entity.Device;
import com.dlc.modules.api.entity.FitCard;
import com.dlc.modules.api.service.CardOrderService;
import com.dlc.modules.api.service.FitCardService;
import com.dlc.modules.api.service.IncomePayDetailService;
import com.dlc.modules.api.service.MkCouponService;
import com.dlc.modules.sys.service.SysIncomePayDetailService;
import com.dlc.modules.api.vo.UserInfoVo;
import org.apache.commons.lang.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * @Auther:YD
 * @Date: Creat in  2018/9/14/014
 */
@RestController
@RequestMapping("/api/cardOrder")//cardOrder
public class CardOredrController extends BaseController{

    private Logger log =  LoggerFactory.getLogger(getClass());

    @Autowired
    private CardOrderService cardOrderService;
    @Autowired
    private FitCardService fitCardService;
    @Autowired
    private FitCardMapper fitCardMapper;
    @Autowired
    private IncomePayDetailService incomePayDetailService;
    @Autowired
    private DeviceMapper deviceMapper;
    @Autowired
    private CouponMapper couponMapper;
    @Autowired
    private SysIncomePayDetailService sysIncomePayDetailService;
    @Autowired
    private MkCouponService mkCouponService;
    @Autowired
    private com.dlc.modules.api.dao.ApiFlashSaleDao apiFlashSaleDao;
    @Autowired
    private com.dlc.modules.api.service.ApiFlashSaleService apiFlashSaleService;
    
    /**
     * 列表
     * @param topicId
     * @param request
     * @return
     */
    @RequestMapping("/queryList")
    public R queryList(@RequestParam Map<String,Object> queryMap, HttpServletRequest request){
        /*getUserId(request)*/
        queryMap.put("userId", getUserId(request));
        Query query =new Query(queryMap);
        List<Map<String,Object>> queryList = cardOrderService.selectCardOrderList(query);
        int total = cardOrderService.queryCardOrderCount(query);
        PageUtils pageUtil = new PageUtils(queryList,total,query.getLimit(), query.getPage());
        return R.reOk(pageUtil);
    }


    /**
     *  @Auther:YD
     *  @parameters:健身卡id：cardId,paySum总价，wrist手环类型，wristPrice手环价格，storeAddressId门店id，userAddressId收货地址id，sendTyp配送方式
     *  卡订单
     */
    @RequestMapping("/createOrder")
    public R createFitCardOrder(@RequestParam Map<String,Object> params, HttpServletRequest request){
        log.info("创建订单："+ params +"========================");
        BigDecimal paySum = new BigDecimal(String.valueOf(params.get("paySum")));   //实际付款金额
        if(paySum.compareTo(BigDecimal.ZERO) == -1){
            //return  R.reError("金额不能为负数！该交易存在恶意攻击风险, 已被标记");
        }
        UserInfoVo user = getUserVo(request);
        //根据卡id查询出健身卡详情
        //Map<String,Object> fitCard = fitCardService.queryFitCardInfo(Long.valueOf(String.valueOf(params.get("fitCardId"))));
        //查询用户历史健身卡订单  (20190311 改查设备信息表)
        //Map<String,Object> cardOrderMap = cardOrderService.queryCardInfoByUserId(user.getUserId());
        Device device = deviceMapper.selectUserValidity(user.getUserId());
        boolean isValidity = true;
        if(device == null) {
    		isValidity = false;
    		device = deviceMapper.selectByUser(user.getUserId());
    	}
        log.info("创建订单device："+ device +"========================");
        //卡实际金额是否和传来的金额一致
        //Map<String,Object> fitCard = fitCardService.queryFitCardInfo(Long.valueOf(String.valueOf(params.get("fitCardId"))));
        FitCard fitCard = fitCardMapper.getFitCardInfo(Long.valueOf(String.valueOf(params.get("fitCardId"))));
        if(fitCard == null) {
        	return R.error("卡套餐不存在");
        }
        // ===== 限时秒杀：命中活动+商品且当前可抢，则用秒杀价作权威成交价(一口价,不分新老),绕过续费 nextPrice =====
        BigDecimal flashPrice = null;
        String fsaRaw = params.get("flashSaleActivityId") == null ? null : String.valueOf(params.get("flashSaleActivityId")).trim();
        if (StringUtils.isNotBlank(fsaRaw) && !"null".equals(fsaRaw) && !"undefined".equals(fsaRaw)) {
            Long flashActivityId = Long.valueOf(fsaRaw);
            Long fitCardId = fitCard.getFitCardId(); // 会员卡的商品ID
            // 校验活动+商品当前可抢(时段/库存)，不可抢由 service 抛业务错;下面再校验类型/限购
            Map<String, Object> ap = apiFlashSaleService.checkBuyable(flashActivityId, fitCardId);
            if (toInt(ap.get("bizType")) != 2) { return R.reError("该秒杀活动不是会员卡"); }
            Object plimit = ap.get("purchaseLimit");
            if (plimit != null && StringUtils.isNotBlank(String.valueOf(plimit))) {
                int bought = apiFlashSaleDao.countMemberCardFlashOrders(user.getUserId(), flashActivityId, fitCardId);
                if (bought >= Integer.parseInt(String.valueOf(plimit))) { return R.reError("已达该秒杀每人限购上限"); }
            }
            flashPrice = new BigDecimal(String.valueOf(ap.get("flashSalePrice")));
            params.put("flashSaleActivityId", flashActivityId);
            params.put("paySum", flashPrice);
            paySum = flashPrice;
            // 秒杀一口价:不与优惠券叠加,防止"秒杀价再减券额"双重优惠
            params.remove("couponId");
            params.remove("memberCouponId");
        } else {
            // 非法/空值(如前端拼接出的 "null")直接移除,防止 Service 层 Long.valueOf 解析炸
            params.remove("flashSaleActivityId");
        }
        // 权益类型会员卡(cardNature=1)须持有效权益的 -38 校验在 CardOrderServiceImpl.createFitCardOrder
        // 统一拦截(覆盖手动下单+自动代扣两条路径),此处不再重复
        boolean isNewUser = !sysIncomePayDetailService.hasValidCardPurchase(user.getUserId());
        BigDecimal cardPrice = fitCard.resolveSalePrice(isNewUser);
        if(flashPrice != null){
            cardPrice = flashPrice; //秒杀价即成交价
        } else {
            // 普通购卡金额以服务端会员卡价格为准，不能让客户端自报更低金额再叠加优惠券。
            params.put("paySum", cardPrice);
            paySum = cardPrice;
        }
        /*if(device != null) {
        	params.put("autoPay", device.getAutoPay()); //是否自动续费
	        params.put("nextPrice", device.getNextPrice());
	        params.put("nextPrice2", device.getNextPrice2());
	        params.put("nextPrice3", device.getNextPrice3());
	        params.put("nextPriceTitle", device.getNextPriceTitle());
	        params.put("nextPriceTitle2", device.getNextPriceTitle2());
	        params.put("nextPriceTitle3", device.getNextPriceTitle3());
	        params.put("useCount", fitCard.get("useCount")); //次卡
	        params.put("type", device.getType()); //次卡
        }else if(fitCard != null) {*/
	        params.put("autoPay", fitCard.getAutoPay()); //是否自动续费
	        params.put("nextPrice", fitCard.getNextPrice());
	        params.put("nextPrice2", fitCard.getNextPrice2());
	        params.put("nextPrice3", fitCard.getNextPrice3());
	        params.put("nextPriceTitle", fitCard.getNextPriceTitle());
	        params.put("nextPriceTitle2", fitCard.getNextPriceTitle2());
	        params.put("nextPriceTitle3", fitCard.getNextPriceTitle3());
	        params.put("useCount", fitCard.getUseCount()); //次卡
	        params.put("type", fitCard.getCardType()); //次卡
	        params.put("storeAddrIds", StringUtils.isBlank(fitCard.getStoreAddrIds()) ? "" : fitCard.getStoreAddrIds());
        //}
        
        Map<String,Object> map = new HashMap<>();
        if (device != null){
        	if(device.getType() == 10 && fitCard.getCardType() != 10) {
        		//return R.error("本次续费只能是次卡");
        		isValidity = false;
        	}
        	if(device.getType() != 10 && fitCard.getCardType() == 10) {
        		return R.error("非次卡不可续费次卡");
        	}
        	params.put("deviceId", device.getDeviceId());
        	if(isValidity) {
        		params.put("oldValidityDate", device.getValidityDate());
        		SimpleDateFormat df=new SimpleDateFormat("yyyy-MM-dd 08:00:00");
        		//续费:在原有效期基础上顺延validity天,原有效期已含"当天"语义,这里不能再减1
        		String validityDate = df.format(device.getValidityDate().getTime() + fitCard.getValidity() * 24l * 60l * 60l * 1000l);
        		params.put("validityDate", validityDate);
        	}else{
        		SimpleDateFormat df=new SimpleDateFormat("yyyy-MM-dd 08:00:00");
        		//新周期从"今天"起算,今天算第1天,故减1天,避免比配置天数多算1天(过期判定按日期、含当天有效)
            	String validityDate = df.format((new Date()).getTime() + Math.max(0, fitCard.getValidity() - 1) * 24l * 60l * 60l * 1000l);
            	params.put("validityDate", validityDate); 
        	}

            if(isValidity && fitCard.getFitCardId().equals(device.getFitCardId())) {
            	params.put("buyCount", device.getBuyCount() + 1);
                
                //续费
            	String[] s1 = CommonUtil.tryStrings(fitCard.getNextPriceTitle());
            	if (s1.length > 0 && device.getBuyCount() >= 1 && fitCard.getNextPrice() != null && fitCard.getNextPrice().compareTo(BigDecimal.ZERO) > 0) {//次月扣款金额
            		cardPrice = fitCard.getNextPrice();
                }
            	String[] s2 = CommonUtil.tryStrings(fitCard.getNextPriceTitle2());
                if (device.getBuyCount() > s1.length && fitCard.getNextPrice2() != null && fitCard.getNextPrice2().compareTo(BigDecimal.ZERO) > 0) {//次月扣款金额
                	cardPrice = fitCard.getNextPrice2();
                }
                String[] s3 = CommonUtil.tryStrings(fitCard.getNextPriceTitle3());
                if (device.getBuyCount() > s1.length + s2.length && fitCard.getNextPrice3() != null && fitCard.getNextPrice3().compareTo(BigDecimal.ZERO) > 0) {//次月扣款金额
                	cardPrice = device.getNextPrice3();
                }
                //秒杀命中时秒杀价一口价,不被续费 nextPrice 覆盖
                params.put("paySum", flashPrice != null ? flashPrice : cardPrice);
            }else{
            	params.put("buyCount", 1);
            }           

            applyCouponPricing(params, user, fitCard, isNewUser);
            map = cardOrderService.createFitCardOrder(user,params,1);
        }else {
        	SimpleDateFormat df=new SimpleDateFormat("yyyy-MM-dd 08:00:00");
        	//新周期从"今天"起算,今天算第1天,故减1天,避免比配置天数多算1天(过期判定按日期、含当天有效)
        	String validityDate = df.format((new Date()).getTime() + Math.max(0, fitCard.getValidity() - 1) * 24l * 60l * 60l * 1000l);
        	params.put("validityDate", validityDate);     
            params.put("buyCount", 1);   	
            
            applyCouponPricing(params, user, fitCard, isNewUser);
            //第一次购卡
            map = cardOrderService.createFitCardOrder(user,params,0);
        }
        /*if(map != null && CommonUtil.tryToBigDecimal(String.valueOf(map.get("paySum"))).compareTo(BigDecimal.ZERO) <= 0){
	        //更新健身卡订单
        	try {
		        log.info("-------不用付款更新健身卡订单=========" );
		        String orderNo = String.valueOf(map.get("orderNo"));
		        int res = cardOrderService.updateCardOrder(orderNo, BigDecimal.ZERO, "", ConfigConstant.WXPAY, 0);
		        if (res > 0) {
		            log.info("=========添加自动续费收支明细==========");
		            incomePayDetailService.saveIncomePayDetail(orderNo,"",BigDecimal.ZERO,ConfigConstant.WXPAY);
		        }
        	}catch(Exception e) {
        		e.printStackTrace();
        	}
        }*/
        return R.reOk(map);
    }

    /**
     * 会员卡优惠统一收口：旧券沿用原校验；新营销券按业务类型2校验商品、门店、门槛并重算抵扣。
     * 这里只把服务端计算结果传给事务 Service，真正占用仍在订单插入后通过条件更新完成。
     */
    private void applyCouponPricing(Map<String, Object> params, UserInfoVo user,
                                    FitCard fitCard, boolean isNewUser) {
        boolean hasLegacyCoupon = params.get("couponId") != null
                && StringUtils.isNotBlank(String.valueOf(params.get("couponId")));
        boolean hasMarketingCoupon = params.get("memberCouponId") != null
                && StringUtils.isNotBlank(String.valueOf(params.get("memberCouponId")));
        if (hasLegacyCoupon && hasMarketingCoupon) {
            throw new RRException("同一订单不能同时使用两张优惠券",
                    CodeAndMsg.ERROR_COUPON_INVALID.getCode());
        }
        BigDecimal orderAmount = new BigDecimal(String.valueOf(params.get("paySum")));
        if (hasLegacyCoupon) {
            Coupon coupon = couponMapper.selectByCouponId(
                    Long.valueOf(String.valueOf(params.get("couponId"))));
            if (coupon == null) {
                throw new RRException("优惠券不存在", CodeAndMsg.ERROR_COUPON_INVALID.getCode());
            }
            if (coupon.getLimitPrice() != null && coupon.getLimitPrice().compareTo(orderAmount) > 0) {
                throw new RRException("优惠券门槛未达到", CodeAndMsg.ERROR_COUPON_INVALID.getCode());
            }
            return;
        }
        if (!hasMarketingCoupon) {
            return;
        }
        if (params.get("storeAddressId") == null
                || StringUtils.isBlank(String.valueOf(params.get("storeAddressId")))) {
            throw new RRException("使用优惠券时必须选择购买门店",
                    CodeAndMsg.ERROR_COUPON_INVALID.getCode());
        }
        Long storeId = Long.valueOf(String.valueOf(params.get("storeAddressId")));
        BigDecimal discount = mkCouponService.calcCouponDiscount(
                Long.valueOf(String.valueOf(params.get("memberCouponId"))),
                user.getUserId(), fitCard.getFitCardId(), 2, storeId, orderAmount, isNewUser);
        if (discount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new RRException("优惠券不可用于当前会员卡",
                    CodeAndMsg.ERROR_COUPON_INVALID.getCode());
        }
        params.put("couponDiscountAmount", discount);
    }

    /** 宽松取整：null/非数字返回 0（用于秒杀活动 map 字段解析） */
    private int toInt(Object v) {
        if (v == null) {
            return 0;
        }
        try {
            return Integer.parseInt(String.valueOf(v).trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
