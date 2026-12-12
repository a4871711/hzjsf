package com.dlc.modules.api.controller;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.dlc.common.utils.CommonUtil;
import com.dlc.common.utils.DateUtils;
import com.dlc.common.utils.DouyinOpenService;
import com.dlc.common.utils.DouyinPrepareResult;
import com.dlc.common.utils.DouyinVerifyResult;
import com.dlc.common.utils.R;
import com.dlc.modules.api.dao.CouponMapper;
import com.dlc.modules.api.entity.Coupon;
import com.dlc.modules.api.service.CouponService;
import com.dlc.modules.api.vo.UserInfoVo;
import com.dlc.modules.sys.dao.SysUserDao;
import com.dlc.modules.sys.entity.SysCouponEntity;
import com.dlc.modules.sys.entity.SysStoreAddressEntity;
import com.dlc.modules.sys.service.SysCouponService;
import com.dlc.modules.sys.service.SysIncomePayDetailService;
import com.dlc.modules.sys.service.SysStoreAddressService;

import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * @author LXK
 * @date 2018/9/12 9:19
 * 优惠卷
 */
@RestController
@RequestMapping("/api/coupon")//coupon
public class ApiCouponController extends BaseController {

    private static final Logger log = LoggerFactory.getLogger(ApiCouponController.class);
    private static final String MEITUAN_API_BASE = "http://qsg.wuminginfo.com/api/meituan/";

    @Autowired
    private com.dlc.modules.api.service.LegacyCouponScopeService legacyCouponScopeService;

    @Autowired
    private CouponService couponService;
    @Autowired
    private SysCouponService sysCouponService;
    @Autowired
    private SysUserDao sysUserDao;
    @Autowired
    private CouponMapper couponMapper;
    @Autowired
    private DouyinOpenService douyinOpenService;
    @Autowired
    private SysStoreAddressService sysStoreAddressService;
    @Autowired
    private SysIncomePayDetailService sysIncomePayDetailService;

    @RequestMapping("/usableForPrivateOrder")
    public R usableForPrivateOrder(Long productId, Long storeId, BigDecimal amount, HttpServletRequest request) {
        return R.reOk(legacyCouponScopeService.usableForPrivate(getUserId(request), productId, storeId, amount));
    }

    private static final String NEW_USER_COUPON_FAIL_MSG = "该客户非新人，发放失败";
    private static final String NEW_USER_COUPON_DUPLICATE_MSG = "非常抱歉，此团购券仅限新人使用，不支持核销，需平台直接购买！谢谢！";

    /**
     * 优惠卷列表
     * */
    @RequestMapping("/couponList")
    public R couponList(HttpServletRequest request,Integer couponStatus
    		, @RequestParam(required=false) Long storeAddrId
    		, @RequestParam(required=false) BigDecimal paySum
    		, @RequestParam(required=false) Long fitCardId
    		, @RequestParam(required=false) String couponType){
    	UserInfoVo user = getUserVo(request);        
        List<Map<String,Object>> list = couponService.couponList(user.getUserId(),couponStatus,storeAddrId,paySum,fitCardId, parseCouponTypeList(couponType));
        return R.reOk(list);
    }
    /**
     *  @Auther:YD
     *  @parameters:
     *  健身卡绑定优惠券
     */
    @RequestMapping("/bindingCoupon")
    public R bindingCoupon(@RequestParam Map<String,Object> params){
        couponService.bindingCoupon(params);
        return R.reOk();
    }
    /**
     *  @Auther:YD
     *  @parameters:
     *  优惠券详情
     */
    @RequestMapping("/coupon")
    public R coupon(Long couponId){
    	Coupon detail = couponService.selectByCouponId(couponId);
        return R.reOk(detail);
    }


    /**
     *  @Auther:YD
     *  @parameters:
     *  扣除优惠券
     */
    @RequestMapping("/deductCoupon")
    public R deductCoupon(String orderNo, Coupon coupon){
        return R.reOk(couponService.deductCoupon(orderNo,coupon));
    }
    
	
	/**
	 * 系统优惠券信息
	 */	
	@RequestMapping("/sysCoupon")
    public R sysCoupon(Long couponId){
		SysCouponEntity data = sysCouponService.selectSysCouponById(couponId);
        return R.reOk(data);
    }
	
	/**
     * app端领取/核销系统优惠券
     * storeAddrId 门店地址ID（验券时必填，用于读取美团/抖音门店配置）
     * verifyType 可选：douyin=抖音团购核销，不传或其它=美团
     */
    @RequestMapping("/sendSysCoupon")
    public R sendCoupon(@RequestParam(required=false) Long couponId, @RequestParam(required=false) String storeAddrId,
    		@RequestParam(required=false) String couponCode,
    		@RequestParam(required=false) String verifyType, HttpServletRequest request) {
        Long userId = getUserId(request);
        // 平台核销成功后若后续失败，catch 中撤销
        boolean platformVerified = false;
        boolean verifyIsDouyin = false;
        DouyinVerifyResult douyinVerifyResult = null;
        String meituanStoreIdCancel = null;
        String meituanNumCancel = null;
        Long meituanDealIdCancel = null;

        try {
	    	SysCouponEntity sysCoupon = null;
	    	int couponType = 0;
	    	Long issueGoodsId = null;
	    	Long verifyStoreAddrId = null;
	    	BigDecimal verifyAmount = null;
	    	BigDecimal platformOriginalAmount = null;
	    	String verifyCode = null;
	    	String verifyCertId = null;
	    	String verifyDealTitle = null;
	    	Integer amountSource = null;
	    	Integer settleSyncStatus = null;
	    	//验券
	    	if(StringUtils.isNotBlank(couponCode)) {
	    		if(StringUtils.isBlank(storeAddrId)) {
	    			throw new Exception("请选择门店");
	    		}
	    		Long parsedStoreAddrId = Long.valueOf(storeAddrId.trim());
	    		SysStoreAddressEntity storeAddress = sysStoreAddressService.queryObject(parsedStoreAddrId);
	    		if(storeAddress == null) {
	    			throw new Exception("门店不存在");
	    		}
	    		boolean isDouyin = "douyin".equalsIgnoreCase(StringUtils.trimToEmpty(verifyType));
	    		if(isDouyin) {
	    			if(StringUtils.isBlank(storeAddress.getDouyinPoiId())) {
	    				throw new Exception("该门店未配置抖音门店ID");
	    			}
	    			String poiId = storeAddress.getDouyinPoiId().trim();
	    			DouyinPrepareResult prepare = douyinOpenService.prepare(couponCode);
	    			List<SysCouponEntity> list = findSysCouponsByDouyinSku(prepare.getSkuId(), prepare.getProductId());
	    			if(list == null || list.isEmpty()) {
	    				throw new Exception("优惠券暂没上架");
	    			}
	    			sysCoupon = pickSysCouponForUser(list, userId);
	    			throwIfSysCouponNotPicked(list, userId, sysCoupon);
	    			String issueErr = checkSysCouponForIssue(sysCoupon);
	    			if(issueErr != null) {
	    				throw new Exception(issueErr);
	    			}
	    			if(StringUtils.isBlank(sysCoupon.getStoreAddrIds())) {
	    				throw new Exception("该优惠券未配置可用门店，不可核销");
	    			}
	    			if(("," + sysCoupon.getStoreAddrIds().trim() + ",").indexOf("," + storeAddrId.trim() + ",") < 0) {
	    				throw new Exception("该优惠券不可在此门店核销");
	    			}
	    			douyinVerifyResult = douyinOpenService.verify(prepare, poiId);
	    			platformVerified = true;
	    			verifyIsDouyin = true;
	    			couponType = 1;
	    			issueGoodsId = parseVerifyGoodsId(prepare.getSkuId(), prepare.getProductId());
	    			verifyStoreAddrId = parsedStoreAddrId;
	    			verifyCode = maskVerifyCode(couponCode);
	    			verifyCertId = douyinVerifyResult != null && StringUtils.isNotBlank(douyinVerifyResult.getCertificateId())
	    					? douyinVerifyResult.getCertificateId().trim() : null;
	    			settleSyncStatus = StringUtils.isNotBlank(verifyCertId) ? 0 : 2;
	    			verifyDealTitle = truncateTitle(StringUtils.isNotBlank(prepare.getSkuTitle())
	    					? prepare.getSkuTitle() : sysCoupon.getCouponTitle());
	    			platformOriginalAmount = prepare.getOriginalAmount();
	    			if(prepare.getPayAmount() != null) {
	    				verifyAmount = prepare.getPayAmount();
	    				amountSource = 1;
	    			} else if(prepare.getOriginalAmount() != null) {
	    				verifyAmount = prepare.getOriginalAmount();
	    				amountSource = 1;
	    			} else if(sysCoupon.getVerifyPrice() != null) {
	    				verifyAmount = sysCoupon.getVerifyPrice();
	    				amountSource = 2;
	    			} else {
	    				verifyAmount = sysCoupon.getCouponPrice();
	    				amountSource = 3;
	    			}
	    		} else {
	    			if(storeAddress.getGoodsIdStoreId() == null) {
	    				throw new Exception("该门店未配置美团门店ID");
	    			}
	    			String meituanStoreId = String.valueOf(storeAddress.getGoodsIdStoreId());
		    		String data = CommonUtil.httpsRequest("http://qsg.wuminginfo.com/api/meituan/meituanPrepareFromApi?storeId=" + meituanStoreId + "&meituanNum=" + couponCode, "GET", null);
		    		if(StringUtils.isBlank(data)) {
		    			throw new Exception("参数错误");
		    		}
		    		JSONObject json = JSONObject.parseObject(data);
		    		if(json == null || json.isEmpty()) {
		    			throw new Exception("参数错误");
		    		}
		    		if(json.getInteger("code") != 200) {
		    			throw new Exception(json.getString("msg"));
		    		}
		    		json = json.getJSONObject("data");
		    		if(!json.getString("code").equals("OP_SUCCESS")) {
		    			throw new Exception(json.getString("msg"));
		    		}
		    		JSONObject meituanPrepareData = json.getJSONObject("data");
		    		SysCouponEntity search = new SysCouponEntity();
		    		search.setGoodsId(meituanPrepareData.getLong("dealGroupId"));
		    		search.setCouponStatus(1L);
		    		List<SysCouponEntity> list = sysCouponService.selectSysCouponList(search);
		    		if(list == null || list.isEmpty()) {
		    			throw new Exception("优惠券暂没上架");
		    		}
		    		sysCoupon = pickSysCouponForUser(list, userId);
		    		throwIfSysCouponNotPicked(list, userId, sysCoupon);
		    		String issueErr = checkSysCouponForIssue(sysCoupon);
		    		if(issueErr != null) {
		    			throw new Exception(issueErr);
		    		}
		    		if(StringUtils.isBlank(sysCoupon.getStoreAddrIds())) {
		    			throw new Exception("该优惠券未配置可用门店，不可核销");
		    		}
		    		if(("," + sysCoupon.getStoreAddrIds().trim() + ",").indexOf("," + storeAddrId.trim() + ",") < 0) {
		    			throw new Exception("该优惠券不可在此门店核销");
		    		}
		    		couponType = 2;
		    		issueGoodsId = meituanPrepareData.getLong("dealGroupId");
		    		meituanStoreIdCancel = meituanStoreId;
		    		meituanNumCancel = couponCode;
		    		meituanDealIdCancel = issueGoodsId;
		    		data = CommonUtil.httpsRequest("http://qsg.wuminginfo.com/api/meituan/meituanHexiaoFromApi?storeId=" + meituanStoreId + "&meituanNum=" + couponCode + "&count=1", "GET", null);
		    		if(StringUtils.isBlank(data)) {
		    			throw new Exception("参数错误");
		    		}
		    		json = JSONObject.parseObject(data);
		    		if(json == null || json.isEmpty()) {
		    			throw new Exception("参数错误");
		    		}
		    		if(json.getInteger("code") != 200) {
		    			throw new Exception(json.getString("msg"));
		    		}
		    		JSONObject meituanHexiaoOuter = json.getJSONObject("data");
		    		if(!meituanHexiaoOuter.getString("code").equals("OP_SUCCESS")) {
		    			throw new Exception(meituanHexiaoOuter.getString("msg"));
		    		}
		    		platformVerified = true;
		    		verifyStoreAddrId = parsedStoreAddrId;
		    		verifyCode = maskVerifyCode(couponCode);
		    		MeituanVerifyMeta mtMeta = extractMeituanVerifyMeta(
		    				meituanPrepareData, extractFirstJsonObject(meituanHexiaoOuter.get("data")), sysCoupon);
		    		verifyDealTitle = truncateTitle(StringUtils.isNotBlank(mtMeta.dealTitle)
		    				? mtMeta.dealTitle : sysCoupon.getCouponTitle());
		    		platformOriginalAmount = mtMeta.originalAmount;
		    		if(mtMeta.payAmount != null) {
		    			verifyAmount = mtMeta.payAmount;
		    			amountSource = 1;
		    		} else if(sysCoupon.getVerifyPrice() != null) {
		    			verifyAmount = sysCoupon.getVerifyPrice();
		    			amountSource = 2;
		    		} else {
		    			verifyAmount = sysCoupon.getCouponPrice();
		    			amountSource = 3;
		    		}
	    		}
	    	}
	    	if(sysCoupon == null) {
	    		sysCoupon = sysCouponService.selectSysCouponById(couponId);
	    	}
	        if(sysCoupon == null) {
	        	throw new Exception("参数错误");
	        }
	        if(!isSysCouponOnShelf(sysCoupon)) {
	        	throw new Exception("优惠券已下架");
	        }
	        String issueErr = checkSysCouponForIssue(sysCoupon);
	        if(issueErr != null) {
	        	throw new Exception(issueErr);
	        }
	        if(isNewUserCoupon(sysCoupon)) {
	        	if(sysIncomePayDetailService.hasValidCardPurchase(userId)) {
	        		throw new Exception(NEW_USER_COUPON_FAIL_MSG);
	        	}
	        	if(hasClaimedNewUserCoupon(userId)) {
	        		throw new Exception(NEW_USER_COUPON_DUPLICATE_MSG);
	        	}
	        }

	        Map<String, Object> updateMap = new HashMap<String, Object>();
	        Date vDate = DateUtils.addDate(new Date(), sysCoupon.getValidity().intValue());
	        updateMap.put("couponMoney", sysCoupon.getCouponPrice());
	        updateMap.put("validDay", vDate);
	        updateMap.put("limitPrice", sysCoupon.getLimitPrice());
	        updateMap.put("couponTitle", sysCoupon.getCouponTitle());
	        updateMap.put("storeAddrIds", StringUtils.isNotBlank(storeAddrId) ? storeAddrId.trim() : sysCoupon.getStoreAddrIds());
	        updateMap.put("sysCouponId", sysCoupon.getSysCouponId());
	        if(issueGoodsId != null) {
	        	updateMap.put("goodsId", issueGoodsId);
	        } else if(sysCoupon.getGoodsId() != null) {
	        	updateMap.put("goodsId", sysCoupon.getGoodsId());
	        }
	        updateMap.put("fitCardIds", sysCoupon.getFitCardIds());
	        updateMap.put("privateProductIds", sysCoupon.getPrivateProductIds());
	        updateMap.put("operateStoreId", 0);
	        updateMap.put("operateStore", null);
	        updateMap.put("userId", userId);
	        updateMap.put("couponType", couponType);
	        updateMap.put("couponNew", sysCoupon.getCouponNew());
	        if(couponType == 1 || couponType == 2) {
	        	updateMap.put("verifyStoreAddrId", verifyStoreAddrId);
	        	updateMap.put("verifyAmount", verifyAmount);
	        	updateMap.put("platformOriginalAmount", platformOriginalAmount);
	        	updateMap.put("verifyCode", verifyCode);
	        	updateMap.put("verifyCertId", verifyCertId);
	        	updateMap.put("verifyDealTitle", verifyDealTitle);
	        	updateMap.put("amountSource", amountSource);
	        	updateMap.put("settleSyncStatus", settleSyncStatus);
	        }
	        sysUserDao.insertCouponInfo(updateMap);

	        SysCouponEntity up = new SysCouponEntity();
	        up.setSysCouponId(sysCoupon.getSysCouponId());
	        long sendCount = sysCoupon.getSendCount() == null ? 0L : sysCoupon.getSendCount().longValue();
	        up.setSendCount(sendCount + 1);
	        sysCouponService.updateSysCoupon(up);
        } catch (Exception e) {
        	if(platformVerified) {
        		if(verifyIsDouyin) {
        			if(douyinVerifyResult != null) {
        				douyinOpenService.cancelVerify(douyinVerifyResult.getCertificateId(), douyinVerifyResult.getVerifyId());
        			}
        		} else {
        			meituanReverseConsume(meituanStoreIdCancel, meituanNumCancel, meituanDealIdCancel);
        		}
        	}
        	log.warn("sendSysCoupon失败: {}", e.getMessage());
        	return R.error(StringUtils.isNotBlank(e.getMessage()) ? e.getMessage() : "操作失败");
        }
        return R.reOk();
    }

    /** 撤销美团验券（仅发起请求并记录日志，不校验返回结果） */
    private void meituanReverseConsume(String meituanStoreId, String meituanNum, Long dealId) {
    	if(dealId == null) {
    		log.warn("美团撤销核销跳过：dealId 为空 storeId={}, num={}", meituanStoreId, meituanNum);
    		return;
    	}
    	String url = MEITUAN_API_BASE + "meituanReverseConsumeFromApi?storeId=" + meituanStoreId
    			+ "&meituanNum=" + meituanNum + "&dealId=" + dealId;
    	try {
    		log.info("美团撤销核销请求: {}", url);
    		String data = CommonUtil.httpsRequest(url, "GET", null);
    		log.info("美团撤销核销响应: {}", data);
    	} catch (Exception e) {
    		log.warn("美团撤销核销请求异常 storeId={}, num={}", meituanStoreId, meituanNum, e);
    	}
    }

    /** 发券前校验，避免核销成功后因配置缺失 NPE */
    private String checkSysCouponForIssue(SysCouponEntity sysCoupon) {
    	if(sysCoupon.getValidity() == null) {
    		return "优惠券有效天数未配置，请联系管理员";
    	}
    	if(sysCoupon.getCouponPrice() == null) {
    		return "优惠券金额未配置，请联系管理员";
    	}
    	return null;
    }

    /** 抖音 sku_id / product_id 与 sys_coupon.douyin_sku_id 匹配，空值不参与 */
    private List<SysCouponEntity> findSysCouponsByDouyinSku(String skuId, String productId) {
    	SysCouponEntity search = new SysCouponEntity();
    	search.setCouponStatus(1L);
    	List<SysCouponEntity> all = sysCouponService.selectSysCouponList(search);
    	if(all == null || all.isEmpty()) {
    		return all;
    	}
    	List<SysCouponEntity> matched = new ArrayList<SysCouponEntity>();
    	for(SysCouponEntity item : all) {
    		if(DouyinOpenService.douyinSkuMatches(item.getDouyinSkuId(), skuId, productId)) {
    			matched.add(item);
    		}
    	}
    	return matched;
    }

    /** couponStatus：1上架 2下架；已删除记录查不到 */
    private boolean isSysCouponOnShelf(SysCouponEntity sysCoupon) {
    	return sysCoupon != null && sysCoupon.getCouponStatus() != null && sysCoupon.getCouponStatus().equals(1L);
    }

    private boolean isNewUserCoupon(SysCouponEntity sysCoupon) {
    	return sysCoupon != null && sysCoupon.getCouponNew() != null && sysCoupon.getCouponNew().equals(1L);
    }

    /** 当前账号、同手机号或同 openid 是否已领过新人券 */
    private boolean hasClaimedNewUserCoupon(Long userId) {
    	return userId != null && couponMapper.countNewUserCouponByUserId(userId) > 0;
    }

    /** couponType 多选：0平台发放 1抖音 2美团，英文逗号分隔 */
    private List<Integer> parseCouponTypeList(String couponType) {
    	if(StringUtils.isBlank(couponType)) {
    		return null;
    	}
    	List<Integer> list = new ArrayList<Integer>();
    	for(String part : couponType.split(",")) {
    		if(StringUtils.isBlank(part)) {
    			continue;
    		}
    		list.add(Integer.valueOf(part.trim()));
    	}
    	return list.isEmpty() ? null : list;
    }

    /** 验券返回的 sku_id / product_id 写入 coupon.goodsId */
    private Long parseVerifyGoodsId(String skuId, String productId) {
    	if(StringUtils.isNotBlank(skuId)) {
    		return parseLongId(skuId.trim());
    	}
    	if(StringUtils.isNotBlank(productId)) {
    		return parseLongId(productId.trim());
    	}
    	return null;
    }

    private Long parseLongId(String idStr) {
    	try {
    		return Long.valueOf(idStr);
    	} catch(NumberFormatException e) {
    		return null;
    	}
    }

    private SysCouponEntity pickSysCouponForUser(List<SysCouponEntity> list, Long userId) {
    	for(SysCouponEntity item : list) {
    		if(!isSysCouponOnShelf(item)) {
    			continue;
    		}
    		if(isNewUserCoupon(item) && !canReceiveNewUserCoupon(userId)) {
    			continue;
    		}
    		return item;
    	}
    	return null;
    }

    private void throwIfSysCouponNotPicked(List<SysCouponEntity> list, Long userId, SysCouponEntity sysCoupon) throws Exception {
    	if(sysCoupon != null) {
    		return;
    	}
    	if(hasNewUserCouponInList(list) && hasClaimedNewUserCoupon(userId)) {
    		throw new Exception(NEW_USER_COUPON_DUPLICATE_MSG);
    	}
    	throw new Exception("优惠券您已经领取过了");
    }

    private boolean hasNewUserCouponInList(List<SysCouponEntity> list) {
    	if(list == null || list.isEmpty()) {
    		return false;
    	}
    	for(SysCouponEntity item : list) {
    		if(isNewUserCoupon(item) && isSysCouponOnShelf(item)) {
    			return true;
    		}
    	}
    	return false;
    }

    private boolean canReceiveNewUserCoupon(Long userId) {
    	return userId != null
    			&& !sysIncomePayDetailService.hasValidCardPurchase(userId)
    			&& !hasClaimedNewUserCoupon(userId);
    }

    /** 核销券码脱敏：保留前4后4（短码中间掩码，最长不超过64字符） */
    private static String maskVerifyCode(String rawCode) {
    	if(StringUtils.isBlank(rawCode)) {
    		return null;
    	}
    	String code = rawCode.trim();
    	int len = code.length();
    	if(len <= 4) {
    		return "****";
    	}
    	if(len <= 8) {
    		return code.substring(0, 2) + "****" + code.substring(len - 2);
    	}
    	return code.substring(0, 4) + "****" + code.substring(len - 4);
    }

    /** 团购商品名称快照安全截断至 128 字符，避免超长写库失败 */
    private static String truncateTitle(String title) {
    	if(StringUtils.isBlank(title)) {
    		return null;
    	}
    	String trimmed = title.trim();
    	if(trimmed.length() <= 128) {
    		return trimmed;
    	}
    	int end = 128;
    	if(Character.isHighSurrogate(trimmed.charAt(end - 1))) {
    		end--;
    	}
    	return trimmed.substring(0, end);
    }

    private static final String[] MEITUAN_ACTUAL_KEYS = {"actualPrice", "actual_price", "payAmount", "pay_amount",
    		"payPrice", "pay_price", "receiptPrice", "receipt_price", "actualAmount", "actual_amount"};
    private static final String[] MEITUAN_DEAL_KEYS = {"dealPrice", "deal_price"};
    private static final String[] MEITUAN_ORIGINAL_KEYS = {"dealMarketPrice", "deal_market_price", "marketPrice",
    		"market_price", "originalAmount", "original_amount", "originalPrice", "original_price"};
    private static final String[] MEITUAN_TITLE_KEYS = {"dealTitle", "deal_title", "dealName", "deal_name",
    		"title", "skuTitle", "sku_title"};

    /** 兼容美团核销返回的 data 为 JSONObject、JSONArray（取首项）或包裹 result 数组/对象 */
    static JSONObject extractFirstJsonObject(Object raw) {
    	if(raw instanceof JSONObject) {
    		JSONObject obj = (JSONObject) raw;
    		if(!obj.containsKey("paymentDetail") && !obj.containsKey("payment_detail")
    				&& !obj.containsKey("dealPrice") && !obj.containsKey("deal_price")) {
    			Object nested = obj.get("result");
    			if(nested instanceof JSONArray) {
    				JSONArray arr = (JSONArray) nested;
    				if(!arr.isEmpty() && arr.get(0) instanceof JSONObject) {
    					return arr.getJSONObject(0);
    				}
    			} else if(nested instanceof JSONObject) {
    				return (JSONObject) nested;
    			}
    		}
    		return obj;
    	}
    	if(raw instanceof JSONArray) {
    		JSONArray arr = (JSONArray) raw;
    		if(!arr.isEmpty() && arr.get(0) instanceof JSONObject) {
    			return arr.getJSONObject(0);
    		}
    	}
    	return null;
    }

    static final class MeituanVerifyMeta {
    	BigDecimal payAmount;
    	BigDecimal originalAmount;
    	String dealTitle;
    }

    /**
     * 防御性提取美团 prepare / hexiao 返回的价格与商品标题，并打印关键字段便于线上核对。
     * 任何解析异常均吞掉并回退模板价/面值，绝不中断已核销的主流程。
     */
    static MeituanVerifyMeta extractMeituanVerifyMeta(JSONObject prepareData, JSONObject hexiaoData, SysCouponEntity sysCoupon) {
    	MeituanVerifyMeta meta = new MeituanVerifyMeta();
    	try {
    		BigDecimal refPrice = (sysCoupon != null && sysCoupon.getVerifyPrice() != null)
    				? sysCoupon.getVerifyPrice()
    				: (sysCoupon != null ? sysCoupon.getCouponPrice() : null);

    		BigDecimal hexiaoDealPrice = firstExtractedPrice(hexiaoData, MEITUAN_DEAL_KEYS, refPrice);
    		BigDecimal prepareDealPrice = firstExtractedPrice(prepareData, MEITUAN_DEAL_KEYS, refPrice);
    		BigDecimal fallbackDealPrice = hexiaoDealPrice != null ? hexiaoDealPrice : prepareDealPrice;

    		// 1) 核销金额优先级（方案A：按顾客真实支付口径，不加回抵用券/神券/立减，避免商家报名的神券活动被误算进实收）：
    		//    hexiao 显式实付 -> prepare 显式实付 -> hexiao paymentDetail(真实支付渠道合计)
    		//    -> prepare paymentDetail -> hexiao 团购售卖价(dealPrice) -> prepare 团购售卖价
    		//    美团北极星接口顶层通常只有 dealPrice(售卖价)，支付与优惠拆分在 paymentDetail 里，
    		//    因此 paymentDetail 必须排在 dealPrice 之前，避免售卖价截胡。
    		BigDecimal pay = firstExtractedPrice(hexiaoData, MEITUAN_ACTUAL_KEYS, refPrice);
    		if(pay == null) {
    			pay = firstExtractedPrice(prepareData, MEITUAN_ACTUAL_KEYS, refPrice);
    		}
    		if(pay == null) {
    			pay = extractPaymentDetailAmount(hexiaoData, refPrice, fallbackDealPrice);
    		}
    		if(pay == null) {
    			pay = extractPaymentDetailAmount(prepareData, refPrice, fallbackDealPrice);
    		}
    		if(pay == null) {
    			pay = hexiaoDealPrice;
    		}
    		if(pay == null) {
    			pay = prepareDealPrice;
    		}
    		meta.payAmount = pay;

    		// 2) 平台原价/门市价
    		BigDecimal orig = firstExtractedPrice(hexiaoData, MEITUAN_ORIGINAL_KEYS, refPrice);
    		if(orig == null) {
    			orig = firstExtractedPrice(prepareData, MEITUAN_ORIGINAL_KEYS, refPrice);
    		}
    		if(orig == null) {
    			orig = hexiaoDealPrice;
    		}
    		if(orig == null) {
    			orig = prepareDealPrice;
    		}
    		meta.originalAmount = orig;

    		// 3) 商品名称
    		String title = firstNonBlankString(hexiaoData, MEITUAN_TITLE_KEYS);
    		if(StringUtils.isBlank(title)) {
    			title = firstNonBlankString(prepareData, MEITUAN_TITLE_KEYS);
    		}
    		meta.dealTitle = title;

    		log.info("美团验券金额采集 preparePriceSnap={}, hexiaoPriceSnap={}, extractedPay={}, extractedOriginal={}, dealTitle={}",
    				buildMeituanPriceSnapshot(prepareData), buildMeituanPriceSnapshot(hexiaoData),
    				meta.payAmount, meta.originalAmount, meta.dealTitle);
    	} catch (Exception e) {
    		log.warn("美团验券金额字段解析异常，已降级使用模板价/面值: {}", e.getMessage());
    	}
    	return meta;
    }

    private static BigDecimal firstExtractedPrice(JSONObject obj, String[] keys, BigDecimal refPrice) {
    	if(obj == null) {
    		return null;
    	}
    	for(String key : keys) {
    		if(obj.containsKey(key) && obj.get(key) != null) {
    			BigDecimal val = normalizeMeituanMoney(key, obj.get(key), refPrice);
    			if(val != null) {
    				return val;
    			}
    		}
    	}
    	return null;
    }

    /**
     * 解析美团 paymentDetail / payment_detail 中的顾客真实支付金额（方案A稳妥口径）：
     * - 真实支付（10=C端美团支付，23/25/26/29=B端/POS/线下认款/分销支付）：计入；
     * - 各类抵扣/立减/优惠（2=抵用券、5=积分、6=立减、8=商户抵用券、12=优惠代码、15=美团立减、
     *   17=商家立减、18=美团商家立减、21=次卡、22=打折卡、24=全渠道会员券、28=商家折上折）：
     *   因美团实时验券接口不区分神券出资方（商家报名的美团神券同样返回抵用券/立减类型），统一不加回；
     *   若明细中未返回真实支付项、仅含抵扣优惠项且存在 dealPrice，则按 dealPrice - 单张优惠合计推算；
     * - 若一单多券导致整单 paymentDetail 合计恰好为 dealPrice 的整数倍(>=2)，按张数折算为单张金额。
     */
    private static BigDecimal extractPaymentDetailAmount(JSONObject obj, BigDecimal refPrice, BigDecimal fallbackDealPrice) {
    	if(obj == null) {
    		return null;
    	}
    	Object raw = obj.containsKey("paymentDetail") ? obj.get("paymentDetail") : obj.get("payment_detail");
    	if(raw == null) {
    		return null;
    	}
    	if(raw instanceof String) {
    		String rawStr = ((String) raw).trim();
    		if((rawStr.startsWith("[") && rawStr.endsWith("]")) || (rawStr.startsWith("{") && rawStr.endsWith("}"))) {
    			try {
    				raw = JSON.parse(rawStr);
    			} catch (Exception ignored) {
    				return null;
    			}
    		} else {
    			return null;
    		}
    	}

    	BigDecimal ownDealPrice = firstExtractedPrice(obj, MEITUAN_DEAL_KEYS, refPrice);
    	BigDecimal dealPrice = ownDealPrice != null ? ownDealPrice : fallbackDealPrice;

    	if(raw instanceof JSONObject) {
    		JSONObject detail = (JSONObject) raw;
    		if(detail.containsKey("amountType") || detail.containsKey("amount_type")) {
    			JSONArray wrapped = new JSONArray();
    			wrapped.add(detail);
    			return extractPaymentDetailArrayAmount(wrapped, refPrice, dealPrice);
    		}
    		String[] keys = {"actualPrice", "actual_price", "payAmount", "pay_amount", "payPrice", "pay_price", "amount"};
    		return firstExtractedPrice(detail, keys, refPrice);
    	}
    	if(raw instanceof JSONArray) {
    		return extractPaymentDetailArrayAmount((JSONArray) raw, refPrice, dealPrice);
    	}
    	return null;
    }

    private static BigDecimal extractPaymentDetailArrayAmount(JSONArray arr, BigDecimal refPrice, BigDecimal dealPrice) {
    	if(arr == null || arr.isEmpty()) {
    		return null;
    	}
    	String[] itemAmountKeys = {"amount", "payAmount", "pay_amount", "actualPrice", "actual_price"};
    	BigDecimal realPaySum = BigDecimal.ZERO;
    	boolean foundRealPay = false;
    	BigDecimal discountSum = BigDecimal.ZERO;
    	boolean foundDiscount = false;
    	BigDecimal untypedSum = BigDecimal.ZERO;
    	boolean foundUntyped = false;
    	BigDecimal allDetailSum = BigDecimal.ZERO;
    	boolean hasTypedItem = false;

    	for(int i = 0; i < arr.size(); i++) {
    		Object item = arr.get(i);
    		if(!(item instanceof JSONObject)) {
    			continue;
    		}
    		JSONObject d = (JSONObject) item;
    		BigDecimal amt = firstExtractedPrice(d, itemAmountKeys, refPrice);
    		if(amt == null) {
    			continue;
    		}
    		allDetailSum = allDetailSum.add(amt);
    		Integer amountType = parseMeituanAmountType(d);
    		if(amountType != null) {
    			hasTypedItem = true;
    			int type = amountType.intValue();
    			if(isMeituanRealPayAmountType(type)) {
    				realPaySum = realPaySum.add(amt);
    				foundRealPay = true;
    			} else if(isMeituanDiscountAmountType(type)) {
    				discountSum = discountSum.add(amt);
    				foundDiscount = true;
    			} else {
    				log.warn("美团验券 paymentDetail 存在未分类的 amountType={}, amount={}", type, amt);
    			}
    		} else if(amt.compareTo(BigDecimal.ZERO) > 0) {
    			untypedSum = untypedSum.add(amt);
    			foundUntyped = true;
    		}
    	}

    	if(foundRealPay) {
    		return divideIfWholeOrderPayment(realPaySum, allDetailSum, dealPrice)
    				.setScale(2, RoundingMode.HALF_UP);
    	}
    	if(hasTypedItem && foundDiscount) {
    		if(dealPrice != null && dealPrice.compareTo(BigDecimal.ZERO) >= 0) {
    			BigDecimal singleDiscount = divideIfWholeOrderPayment(discountSum, allDetailSum, dealPrice);
    			if(singleDiscount.compareTo(dealPrice) <= 0) {
    				return dealPrice.subtract(singleDiscount).setScale(2, RoundingMode.HALF_UP);
    			}
    		}
    		return null;
    	}
    	if(!hasTypedItem && foundUntyped) {
    		return untypedSum.setScale(2, RoundingMode.HALF_UP);
    	}
    	return null;
    }

    private static Integer parseMeituanAmountType(JSONObject item) {
    	Object rawType = item.containsKey("amountType") ? item.get("amountType") : item.get("amount_type");
    	if(rawType == null) {
    		return null;
    	}
    	String str = String.valueOf(rawType).trim();
    	if(str.isEmpty()) {
    		return null;
    	}
    	try {
    		return Integer.valueOf(str);
    	} catch (NumberFormatException e) {
    		return null;
    	}
    }

    /** 真实支付渠道：10=C端美团支付、23=B端美团支付、25=POS支付、26=线下认款平台、29=美团分销支付 */
    private static boolean isMeituanRealPayAmountType(int type) {
    	return type == 10 || type == 23 || type == 25 || type == 26 || type == 29;
    }

    /** 各类抵扣/立减/优惠（统一不计入实收）：2=抵用券、5=积分、6=立减、8=商户抵用券、12=优惠代码、15=美团立减、17=商家立减、18=美团商家立减、21=次卡、22=打折卡、24=全渠道会员券、28=商家折上折 */
    private static boolean isMeituanDiscountAmountType(int type) {
    	return type == 2 || type == 5 || type == 6 || type == 8
    			|| type == 12 || type == 15 || type == 17 || type == 18
    			|| type == 21 || type == 22 || type == 24 || type == 28;
    }

    /** 若一单多券返回了整单 paymentDetail（所有明细合计≈N×dealPrice，N≥2），按张数折算单张实付 */
    private static BigDecimal divideIfWholeOrderPayment(BigDecimal paySum, BigDecimal allDetailSum, BigDecimal dealPrice) {
    	if(paySum == null || dealPrice == null || dealPrice.compareTo(BigDecimal.ZERO) <= 0
    			|| allDetailSum == null || allDetailSum.compareTo(dealPrice) <= 0) {
    		return paySum;
    	}
    	BigDecimal ratio = allDetailSum.divide(dealPrice, 4, RoundingMode.HALF_UP);
    	BigDecimal voucherCount = ratio.setScale(0, RoundingMode.HALF_UP);
    	if(voucherCount.intValue() >= 2) {
    		BigDecimal expected = dealPrice.multiply(voucherCount);
    		BigDecimal tolerance = new BigDecimal("0.02").multiply(voucherCount);
    		if(allDetailSum.subtract(expected).abs().compareTo(tolerance) <= 0) {
    			return paySum.divide(voucherCount, 2, RoundingMode.HALF_UP);
    		}
    	}
    	return paySum;
    }

    /**
     * 兼容美团返回元/分两种单位：
     * - 带小数点直接按元；
     * - 字段名含 fen/cent 明确按分除以 100；
     * - 纯整数结合模板参考价判断是否疑似分单位（raw >= ref*50 且 raw/100 落在合理区间 [ref*0.1, ref*10]）。
     */
    private static BigDecimal normalizeMeituanMoney(String key, Object raw, BigDecimal refPrice) {
    	if(raw == null) {
    		return null;
    	}
    	String str = String.valueOf(raw).trim();
    	if(str.isEmpty()) {
    		return null;
    	}
    	try {
    		BigDecimal val = new BigDecimal(str);
    		if(val.compareTo(BigDecimal.ZERO) < 0) {
    			return null;
    		}
    		String lowerKey = key == null ? "" : key.toLowerCase();
    		if(lowerKey.endsWith("fen") || lowerKey.endsWith("cent") || lowerKey.endsWith("cents")) {
    			return val.divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);
    		}
    		boolean hasDecimal = str.indexOf('.') >= 0;
    		if(!hasDecimal && refPrice != null && refPrice.compareTo(BigDecimal.ZERO) > 0) {
    			boolean isAmountNamed = lowerKey.contains("amount");
    			BigDecimal threshold = isAmountNamed ? new BigDecimal("100") : new BigDecimal("1000");
    			if(val.compareTo(threshold) >= 0 && val.compareTo(refPrice.multiply(new BigDecimal("50"))) >= 0) {
    				BigDecimal inYuan = val.divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);
    				BigDecimal low = refPrice.multiply(new BigDecimal("0.1"));
    				BigDecimal high = refPrice.multiply(new BigDecimal("10"));
    				if(inYuan.compareTo(low) >= 0 && inYuan.compareTo(high) <= 0) {
    					return inYuan;
    				}
    			}
    		}
    		return val.setScale(2, RoundingMode.HALF_UP);
    	} catch (NumberFormatException e) {
    		return null;
    	}
    }

    private static String firstNonBlankString(JSONObject obj, String[] keys) {
    	if(obj == null) {
    		return null;
    	}
    	for(String key : keys) {
    		String val = obj.getString(key);
    		if(StringUtils.isNotBlank(val)) {
    			return val.trim();
    		}
    	}
    	return null;
    }

    private static String buildMeituanPriceSnapshot(JSONObject obj) {
    	if(obj == null || obj.isEmpty()) {
    		return "{}";
    	}
    	String[] observeKeys = {"dealGroupId", "dealId", "dealTitle", "deal_title", "dealName", "count",
    			"dealPrice", "deal_price", "actualPrice", "actual_price", "payAmount", "pay_amount",
    			"payPrice", "pay_price", "dealMarketPrice", "deal_market_price",
    			"paymentDetail", "payment_detail"};
    	JSONObject snap = new JSONObject();
    	for(String k : observeKeys) {
    		if(obj.containsKey(k)) {
    			snap.put(k, obj.get(k));
    		}
    	}
    	snap.put("_keys", obj.keySet());
    	return snap.toJSONString();
    }
}
