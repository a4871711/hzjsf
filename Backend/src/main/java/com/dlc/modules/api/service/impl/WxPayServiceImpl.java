/**
 * Copyright (C), 2015-2018, XXX有限公司
 * FileName: ZfbServiceImpl
 * Author:   Administrator
 * Date:     2018/9/19 21:08
 * Description:
 * History:
 * <author>          <time>          <version>          <desc>
 * 作者姓名           修改时间           版本号              描述
 */
package com.dlc.modules.api.service.impl;

import com.dlc.modules.api.entity.FitCard;
import com.dlc.modules.api.service.FitCardPricingService;
import com.dlc.modules.api.service.FriendInviteService;
import com.dlc.modules.api.dao.FitCardMapper;
import com.alibaba.fastjson.JSONObject;
import com.aliyun.oss.common.utils.HttpUtil;
import com.dlc.common.exception.RRException;
import com.dlc.common.utils.CommonUtil;
import com.dlc.common.utils.ConfigConstant;
import com.dlc.common.utils.HttpRequest;
import com.dlc.common.utils.IPUtils;
import com.dlc.common.utils.PayCommonUtil;
import com.dlc.common.utils.R;
import com.dlc.common.utils.RedisUtils;
import com.dlc.common.utils.UUIDUtil;
import com.dlc.modules.api.dao.CardOrderMapper;
import com.dlc.modules.api.dao.DeviceMapper;
import com.dlc.modules.api.dao.MkMemberCouponApiDao;
import com.dlc.modules.api.dao.StoreAddressMapper;
import com.dlc.modules.api.dao.UserInfoMapper;
import com.dlc.modules.api.entity.CardOrder;
import com.dlc.modules.api.entity.Device;
import com.dlc.modules.api.entity.StoreAddress;
import com.dlc.modules.api.entity.UserInfo;
import com.dlc.modules.api.service.CardOrderService;
import com.dlc.modules.api.service.IncomePayDetailService;
import com.dlc.modules.api.service.WxPayService;
import com.dlc.modules.api.vo.PapPayApplyVo;
import com.dlc.modules.api.vo.UserInfoVo;
import com.dlc.modules.qd.utils.MyConfig;
import com.dlc.modules.qd.utils.WxPayUtils;
import com.github.wxpay.sdk.WXPayUtil;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang.StringUtils;
import org.jdom.JDOMException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.*;

import javax.servlet.http.HttpServletRequest;

/**
 * @author wtdk
 * @date 2018-09-19 21:08
 * @version 1.0
 */
@Service
public class WxPayServiceImpl implements WxPayService {
    @Autowired
    private FriendInviteService friendInviteService;
    private final Logger log = LoggerFactory.getLogger(getClass());
    //签约回调通知url
    private static final String NOTIFY_PREENTRUST_URL = "http://shilijsf.shilisports.com/api/wx/preenTrustNotify";
    //扣款结果回调通知
    private static final String NOTIFY_PAYMENT_URL = "http://shilijsf.shilisports.com/api/wx/papPaymentNotify";
    //微信预签约接口
    private static final String PREENTRUST_URL = "https://api.mch.weixin.qq.com/papay/preentrustweb";
    //申请扣款
    private static final String PAPPAYAPPLY_URL = "https://api.mch.weixin.qq.com/pay/pappayapply";
    //申请解约
    private static final String DELETECONTRACT_URL = "https://api.mch.weixin.qq.com/papay/deletecontract";
    //查询签约
    private static final String QUERY_PREENTRUST_URL = "https://api.mch.weixin.qq.com/papay/querycontract";
    //订单查询
    private static final String PAPORDERQUERY_URL = "https://api.mch.weixin.qq.com/pay/paporderquery";
    //订单退款
    private static final String PAPORDERFUND_URL = "https://api.mch.weixin.qq.com/secapi/pay/refund";
    //小程序支付回调
    private static final String NOTIFY_PROPAY_URL = "https://shilijsf.shilisports.com/api/wx/proPayNotify";
    /*//签约协议号
    private static final String CONTRACT_CODE = "1179165297853071360";
    //签约协议号
    private static final String REQUEST_SERIAL = "1179165297853071361";*/

    @Autowired
    private FitCardMapper fitCardMapper;
    @Autowired
    private FitCardPricingService fitCardPricingService;

    @Autowired
    private UserInfoMapper userInfoMapper;
    @Autowired
    private CardOrderMapper cardOrderMapper;
    @Autowired
    private MkMemberCouponApiDao mkMemberCouponApiDao;
    @Autowired
    private com.dlc.modules.api.service.LegacyCouponScopeService legacyCouponScopeService;
    @Autowired
    private DeviceMapper deviceMapper;
    @Autowired
    private CardOrderService cardOrderService;
    @Autowired
    private IncomePayDetailService incomePayDetailService;
    @Autowired
    private RedisUtils redisUtils;
    
    @Override
    public SortedMap<String, String> appPreenTrustWebParams(UserInfoVo userVo, String orderNo, int type) {
    	SortedMap<String, String> packageParams = new TreeMap<>();
    	try{
    		MyConfig config = new MyConfig();    	
	        packageParams.put("appid", config.getProAppID());
	        packageParams.put("mch_id", config.getMchID());
            CardOrder order = cardOrderMapper.selectByOrderNo(orderNo);
            if (order == null || !java.util.Objects.equals(order.getUserId(), userVo.getUserId())) {
                throw new RRException("会员卡订单不存在或不属于当前会员");
            }
            com.dlc.modules.api.entity.FitCard card = fitCardMapper.getFitCardInfo(order.getCardId());
            if (card == null || card.getAutoPay() == null || card.getAutoPay() <= 0
                    || card.getRenewalPlanId() == null || !card.getRenewalPlanId().matches("[1-9][0-9]{0,19}")) {
                throw new RRException("会员卡未开启自动续费或未配置有效签约模板");
            }
            // 模板按订单关联会员卡读取，已有签约协议仍按原 contractId 扣款。
            packageParams.put("plan_id", card.getRenewalPlanId());
	        packageParams.put("contract_code", orderNo); //商户侧的签约协议号，由商户生成，只能是数字、大小写字母的描述。
	        packageParams.put("request_serial", String.valueOf(Calendar.getInstance().getTimeInMillis())); //商户请求签约时的序列号，要求唯一性。禁止使用0开头，序列号主要用于排序，不作为查询条件，纯数字,范围不能超过Int64的范围（9223372036854775807）。
	        packageParams.put("contract_display_account", StringUtils.isNotBlank(userVo.getPhone())?userVo.getPhone():"矢历运动"); //签约用户的名称，用于页面展示，参数值不支持UTF8非3字节编码的字符，例如表情符号，所以请勿传微信昵称到该字段
	        packageParams.put("notify_url", NOTIFY_PREENTRUST_URL); //用于接收签约成功消息的回调通知地址，以http或https开头，通知url必须为外网可访问的url，不能携带参数。
	        //packageParams.put("version", "1.0"); //版本号 固定值1.0
	        //packageParams.put("return_app", "Y");  //用来控制签约页面结束后的返回路径（不传此参数，则签约完成后停留在微信内）。Y表示返回app, 不填则不返回 注：签约参数appid必须为发起签约的app所有，且在微信开放平台注册过。ios用户点完成按钮才返回app，直接右划关闭页面或左上角不支持返回APP 安卓暂不支持返回APP
	        packageParams.put("timestamp", String.valueOf(Calendar.getInstance().getTimeInMillis() / 1000));
	        packageParams.put("sign", WxPayUtils.createSign("UTF-8", packageParams));
	        log.info("APP发起签约<<packageParams>>{}", packageParams);
    	}catch(Exception e) {
    		return null;
    	}
    	return packageParams;
    }

    @Override
    public Map<String, String> appPreenTrustWeb(UserInfoVo userVo, String orderNo) {
        try {
            MyConfig config = new MyConfig();
            SortedMap<String, String> packageParams = appPreenTrustWebParams(userVo, orderNo, 0);
            String result = CommonUtil.requestWithCert(PREENTRUST_URL,packageParams ,5000,5000);
            log.info("+++++++预签约结果返回++++++++{}", result);
            //Map<String, String> map = WxPayUtils.doXMLParse(result);
            return WxPayUtils.doXMLParse(result);
        } catch (Exception e) {
            log.error("APP发起签约报错=={}",e);
        }
        return null;
    }

    @Transactional
    @Override
    public void updateTrustNotify(Map<String, String> resultMap) {
        String change_type = resultMap.get("change_type");
        if ("ADD".equals(change_type)) { //签约回调
            //String userId = resultMap.get("userId");
            CardOrder cardOrder = cardOrderMapper.selectByOrderNo(resultMap.get("orderNo"));
            UserInfo update = new UserInfo();
            update.setUserId(cardOrder.getUserId());
            update.setWtOpenId(resultMap.get("openid"));
            update.setWtState(1); //签约成功
            update.setContractId(resultMap.get("contract_id")); //委托代扣协议id
            userInfoMapper.updateContract(update);
        }else if ("DELETE".equals(change_type)){ //解约回调
            UserInfo update = new UserInfo();
            update.setWtOpenId(resultMap.get("openid"));
            update.setWtState(2); //解除签约
            update.setContractId(""); //委托代扣协议id resultMap.get("contract_id")
            userInfoMapper.updateCancelContract(update);
            
            Long userId = userInfoMapper.getUserIdByContractId(resultMap.get("contract_id"));
            Device myDevice = deviceMapper.selectUserValidity(userId);
            if(myDevice != null) {
            	Device up = new Device();
            	up.setDeviceId(myDevice.getDeviceId());
            	up.setAutoPay(0);
            	deviceMapper.updateByPrimaryKeySelective(up);
            }
        }
    }

    @Override
    public void firstPapPayment(Map<String, String> resultMap) {
        String orderNo = resultMap.get("orderNo");
        //查询卡订单有没有待支付的微信代扣订单
        //CardOrder cardOrder = cardOrderMapper.selectPapCardOrder(userId);
        CardOrder cardOrder = cardOrderMapper.selectByOrderNo(orderNo);
        if (cardOrder != null) {
        	if(cardOrder.getRealPayment().compareTo(BigDecimal.ZERO) > 0) {
	            String contractId = resultMap.get("contract_id");
	            //发起代扣
	            PapPayApplyVo papPayApply = new PapPayApplyVo();
	            papPayApply.setContractId(contractId);
	            papPayApply.setOutTradeNo(cardOrder.getOrderNo());
	            papPayApply.setTotalFee(cardOrder.getRealPayment().multiply(new BigDecimal("100")).intValue());
	            /*StoreAddress storeAddress = storeAddressMapper.selectByPrimaryKey(cardOrder.getStoreAddressId());
	            if (storeAddress != null) {//地址信息
	                papPayApply.setStoreId(storeAddress.getStoreAddrId());
	                papPayApply.setStoreName(storeAddress.getStoreName());
	                papPayApply.setStoreAddress(storeAddress.getStoreAddrDetail());
	            }*/
		            // 只有真正准备调用微信代扣时才标记为代扣处理中，避免用户放弃签约的订单长期占用优惠券。
		            if (!markAutoPayProcessing(orderNo)) {
		                return;
		            }
		            Map<String, String> result = papPayApply(papPayApply);
		            if(result != null && "SUCCESS".equals(result.get("return_code"))
		                    && "SUCCESS".equals(result.get("result_code"))){
		                //申请扣款成功==等待回调处理卡订单...
		                log.info("第一次发起代扣申请成功");
		            }else if (result != null) {
		                // 申请扣款失败：只取消仍为待支付的订单，并释放本订单占用的营销券。
		                cancelPendingAutoPayOrder(cardOrder, "首次代扣申请失败");
		                log.info("第一次发起代扣申请失败");
	                //解约--让用户重新发起
	                deleteContract(contractId);
		            } else {
		                // 网络异常时无法确定微信是否已受理，保留订单等待回调/查单，不能误取消。
		                log.warn("首次代扣未收到明确微信响应，保留待处理订单,orderNo={}", orderNo);
		            }
        	}else {
        		try {
	        		log.info(">>微信代扣价格为零");
	                //更新健身卡订单
	                log.info("-------微信代扣更新健身卡订单=========" );
	                BigDecimal wallet = cardOrder.getRealPayment();
	                String transaction_id = "";
	                int res = cardOrderService.updateCardOrder(orderNo, wallet, transaction_id, ConfigConstant.WXAUTOPAY, null);
	                if (res > 0) {
	                    log.info("=========添加自动续费收支明细==========");
	                    incomePayDetailService.saveIncomePayDetail(orderNo,transaction_id,wallet,ConfigConstant.WXAUTOPAY);
	                }
        		}catch(Exception e) {
        			log.info(">>微信代扣价格为零异常{}", e);
        		}
        	}
        }
    }


    @Override
    public void papAutoPay() {
        //自动扣费轮询-提前24小时触发扣费申请
        List<Device> list = deviceMapper.selectAutoPayUser();
        if (CollectionUtils.isNotEmpty(list)) {
            for (Device device : list) {//续费
            	try {
            		log.info("定时器任务自动代扣申请-设备信息{}", device);
            		String isPay = redisUtils.get("papAutoPay_" + device.getDeviceId());
            		if(StringUtils.isNotBlank(isPay))continue;
            		createAutoPayCardOrder(device);
            	}catch(Exception e) {
            		log.error("定时器任务自动代扣申请报错=={}",e);
            	}
            }
        }
    }

    @Transactional
    @Override
    public boolean processPapPaymentNotify(Map<String, String> resultMap) {
        if (resultMap == null) {
            return false;
        }
        try {
            MyConfig config = new MyConfig();
            if (!config.getProAppID().equals(resultMap.get("appid"))
                    || !config.getMchID().equals(resultMap.get("mch_id"))) {
                log.warn("微信自动扣费回调商户身份不匹配,orderNo={}", resultMap.get("out_trade_no"));
                return false;
            }

            String orderNo = resultMap.get("out_trade_no");
            String transactionId = resultMap.get("transaction_id");
            String totalFee = resultMap.get("total_fee");
            if (!isValidWechatOrderNo(orderNo) || StringUtils.isBlank(transactionId)
                    || StringUtils.isBlank(totalFee)) {
                log.warn("微信自动扣费回调缺少必填字段,orderNo={}", orderNo);
                return false;
            }

            BigDecimal totalFeeFen = new BigDecimal(totalFee);
            if (totalFeeFen.scale() > 0 || totalFeeFen.compareTo(BigDecimal.ZERO) <= 0) {
                log.warn("微信自动扣费回调金额非正整数分,orderNo={},totalFee={}", orderNo, totalFee);
                return false;
            }
            BigDecimal amount = totalFeeFen.movePointLeft(2).setScale(2);
            int result = cardOrderService.updateAutoPayCardOrder(orderNo, amount, transactionId);
            if (result == CardOrderServiceImpl.AUTO_PAY_SETTLEMENT_APPLIED) {
                int incomeRows = incomePayDetailService.saveIncomePayDetail(
                        orderNo, transactionId, amount, ConfigConstant.WXAUTOPAY);
                if (incomeRows <= 0) {
                    // 订单、会员权益和收支明细必须同成同败，交给微信后续重试。
                    throw new RRException("自动扣费收支明细写入失败,orderNo=" + orderNo);
                }
                friendInviteService.onVerifiedPaid(orderNo, amount, transactionId);
                return true;
            }
            if (result == CardOrderServiceImpl.AUTO_PAY_SETTLEMENT_IDEMPOTENT) {
                log.info("微信自动扣费重复回调已幂等处理,orderNo={}", orderNo);
                friendInviteService.onVerifiedPaid(orderNo, amount, transactionId);
                return true;
            }
            log.warn("微信自动扣费订单拒绝结算,orderNo={}", orderNo);
            return false;
        } catch (NumberFormatException e) {
            log.warn("微信自动扣费回调金额格式错误,orderNo={},totalFee={}",
                    resultMap.get("out_trade_no"), resultMap.get("total_fee"));
            return false;
        } catch (ParseException e) {
            throw new RRException("自动扣费订单处理失败,orderNo=" + resultMap.get("out_trade_no"), e);
        } catch (RRException e) {
            throw e;
        } catch (Exception e) {
            throw new RRException("自动扣费回调校验失败,orderNo=" + resultMap.get("out_trade_no"), e);
        }
    }

    @Transactional
    @Override
    public void processPapPaymentFailure(Map<String, String> resultMap) {
        if (resultMap == null) {
            return;
        }
        try {
            MyConfig config = new MyConfig();
            if (!config.getProAppID().equals(resultMap.get("appid"))
                    || !config.getMchID().equals(resultMap.get("mch_id"))) {
                log.warn("微信自动扣费失败回调商户身份不匹配,orderNo={}", resultMap.get("out_trade_no"));
                return;
            }
            String orderNo = resultMap.get("out_trade_no");
            if (!isValidWechatOrderNo(orderNo)) {
                log.warn("微信自动扣费失败回调订单号不合法,orderNo={}", orderNo);
                return;
            }
            CardOrder cardOrder = cardOrderMapper.selectByOrderNoForUpdate(orderNo);
            if (cardOrder == null || !Integer.valueOf(0).equals(cardOrder.getStatus())
                    || cardOrder.getAutoPay() == null || cardOrder.getAutoPay() <= 0
                    || !Integer.valueOf(ConfigConstant.WXAUTOPAY).equals(cardOrder.getPayType())) {
                log.info("微信自动扣费失败回调无待结束订单,orderNo={}", orderNo);
                return;
            }
            cancelPendingAutoPayOrder(cardOrder, "微信代扣失败回调");
            log.info("微信自动扣费失败订单已结束,orderNo={},errCode={}",
                    orderNo, resultMap.get("err_code"));
        } catch (RRException e) {
            throw e;
        } catch (Exception e) {
            throw new RRException("自动扣费失败回调处理异常,orderNo=" + resultMap.get("out_trade_no"), e);
        }
    }

    @Async
    @Transactional
    @Override
    public void createAutoPayCardOrder(Device device) {
        UserInfo userInfo = userInfoMapper.selectByPrimaryKey(device.getProxyId());
        log.info("定时器任务自动代扣申请-用户信息{}", userInfo);
        //查询是否已签约
        if (StringUtils.isBlank(userInfo.getContractId()) || userInfo.getWtState() != 1) { //签约状态： 0：无签约  1：已签约 2：已解约
            log.info("定时器自动代扣申请-该用户尚未签约成功代扣协议，无法正常发起代扣{}", userInfo);
            return;
        }
        UserInfoVo user = new UserInfoVo();
        user.setUserId(device.getProxyId());
        Map<String,Object> params = new HashMap<>();
        params.put("fitCardId", String.valueOf(device.getFitCardId()));
        FitCard pricingCard = fitCardMapper.getFitCardInfo(device.getFitCardId());
        if (pricingCard == null) throw new RRException("自动续费会员卡不存在");
        FitCardPricingService.Quote quote = fitCardPricingService.autoPayQuote(pricingCard, device);
        BigDecimal price = quote.getPrice();
        params.put("studentBasePrice", quote.getBasePrice());

        params.put("nextPrice", device.getNextPrice());
        params.put("nextPriceTitle", device.getNextPriceTitle());
        params.put("nextPrice2", device.getNextPrice2());
        params.put("nextPriceTitle2", device.getNextPriceTitle2());
        params.put("nextPrice3", device.getNextPrice3());
        params.put("nextPriceTitle3", device.getNextPriceTitle3());
        SimpleDateFormat df=new SimpleDateFormat("yyyy-MM-dd");
    	String validityDate = df.format(device.getValidityDate().getTime() + device.getValidity() * 24l * 60l * 60l * 1000l);
    	params.put("validityDate", validityDate);
    	
        params.put("type", device.getType());
        params.put("buyCount", device.getBuyCount() + 1);
        params.put("oldValidityDate", device.getValidityDate());
        params.put("paySum", String.valueOf(price));
        params.put("autoPay", device.getAutoPay() == null ? "0" : device.getAutoPay().toString()); //自动续费
        params.put("useCount", device.getUseCount()); //可使用次数
        params.put("selecteFree", device.getSelecteFree()); //0: 未勾选免费服务  1：勾选了免费服务
        params.put("deviceId", device.getDeviceId());
        Map<String,Object> map = cardOrderService.createFitCardOrder(user, params,1);
        System.out.println("创建续费订单后返回参数：" + map);
        if (map != null) { //创建自动续费订单成功
            //发起扣款申请
            String orderNo = String.valueOf(map.get("orderNo"));
            //BigDecimal money = new BigDecimal(String.valueOf(map.get("paySum")));
            //发起代扣
            PapPayApplyVo papPayApply = new PapPayApplyVo();
            papPayApply.setContractId(userInfo.getContractId());
            papPayApply.setOutTradeNo(orderNo);
            papPayApply.setTotalFee(price.multiply(new BigDecimal("100")).intValue());
            /*StoreAddress storeAddress = storeAddressMapper.selectByPrimaryKey(device.getStoreAddressId());
            if (storeAddress != null) {//地址信息
                papPayApply.setStoreId(storeAddress.getStoreAddrId());
                papPayApply.setStoreName(storeAddress.getStoreName());
                papPayApply.setStoreAddress(storeAddress.getStoreAddrDetail());
            }*/
            // 先标记代扣处理中，再调微信；标记失败时不会向微信发起资金请求。
            if (!markAutoPayProcessing(orderNo)) {
                return;
            }
            Map<String, String> result = papPayApply(papPayApply);
            if(result != null && "SUCCESS".equals(result.get("return_code"))
                    && "SUCCESS".equals(result.get("result_code"))){
                log.info("定时器自动代扣申请扣款成功{}", result);
                redisUtils.set("papAutoPay_" + device.getDeviceId(), validityDate, 86400 * 3);
            }else if (result != null) {
                CardOrder pendingOrder = cardOrderMapper.selectByOrderNo(orderNo);
                cancelPendingAutoPayOrder(pendingOrder, "定时自动代扣申请失败");
                log.info("定时器自动代扣申请扣款失败{}", result);
            } else {
                log.warn("定时自动代扣未收到明确微信响应，保留待处理订单,orderNo={}", orderNo);
            }
        }

    }

    /**
     * payType=13 在 status=0 期间表示微信代扣正在处理。
     * 这个标记必须在调用微信前写入，否则不允许发起资金请求。
     */
    private boolean markAutoPayProcessing(String orderNo) {
        if (cardOrderMapper.markAutoPayProcessing(orderNo, ConfigConstant.WXAUTOPAY) == 1) {
            return true;
        }
        CardOrder current = cardOrderMapper.selectByOrderNo(orderNo);
        if (current != null && (Integer.valueOf(4).equals(current.getStatus())
                || (Integer.valueOf(0).equals(current.getStatus())
                && Integer.valueOf(ConfigConstant.WXAUTOPAY).equals(current.getPayType())))) {
            log.info("自动扣费订单已发起或已完成，不重复请求微信,orderNo={}", orderNo);
            return false;
        }
        throw new RRException("自动扣费订单无法进入待扣款状态,orderNo=" + orderNo);
    }

    /** 明确申请失败才取消订单；未知结果不走此方法。 */
    private void cancelPendingAutoPayOrder(CardOrder cardOrder, String scene) {
        if (cardOrder == null || cardOrderMapper.cancelPendingOrder(cardOrder.getCardOrderId()) <= 0) {
            return;
        }
        if (cardOrder.getCouponId() != null) legacyCouponScopeService.release(cardOrder.getOrderNo());
        if (cardOrder.getMemberCouponId() != null) {
            int released = mkMemberCouponApiDao.releaseForCardOrder(
                    cardOrder.getMemberCouponId(), cardOrder.getCardOrderId());
            if (released == 0) {
                log.warn("{}，但营销券释放0行,orderNo={},memberCouponId={}",
                        scene, cardOrder.getOrderNo(), cardOrder.getMemberCouponId());
            }
        }
    }

    //https://pay.weixin.qq.com/wiki/doc/api/wxpay_v2/papay/chapter3_3.shtml
    @Override
    public Map<String, String> papPayApply(PapPayApplyVo papPayApply) {
        try {
            MyConfig config = new MyConfig();
            SortedMap<String, String> packageParams = new TreeMap<>();
            packageParams.put("appid", config.getProAppID());
            packageParams.put("mch_id", config.getMchID());
            packageParams.put("nonce_str", WxPayUtils.getRandomStringByLength(19));
            packageParams.put("body", "矢历运动"); //商品或支付单简要描述
            packageParams.put("detail", "自动续费套餐代扣"); //商品或支付单简要描述
            packageParams.put("out_trade_no", papPayApply.getOutTradeNo()); //商户系统内部的订单号,32个字符内、可包含字母
            packageParams.put("total_fee", papPayApply.getTotalFee()+""); //订单总金额，单位为分，只能为整数
            //packageParams.put("fee_type", "CNY"); //默认人民币：CNY
            packageParams.put("notify_url", NOTIFY_PAYMENT_URL); //接受扣款结果异步回调通知的url, 以http或https开头，通知url必须为外网可访问的url，不能携带参数。
            packageParams.put("trade_type", "PAP"); //交易类型 PAP：微信委托代扣支付
            packageParams.put("contract_id", papPayApply.getContractId());  //签约成功后，微信返回的委托代扣协议id
            /*if (papPayApply.getStoreId() != null) {
                JSONObject scene = new JSONObject();
                JSONObject info = new JSONObject();
                info.put("id", papPayApply.getStoreId());//门店唯一标识
                info.put("name", papPayApply.getStoreName());//门店名称
                info.put("address", papPayApply.getStoreAddress());//门店详细地址
                //info.put("area_code", "441900");//441900
                scene.put("store_info", info);
                packageParams.put("scene_info", scene.toJSONString());  //该字段用于上报场景信息,目前支持上报实际门店信息,该字段为JSON对象数据
            }*/
            packageParams.put("timestamp", String.valueOf(Calendar.getInstance().getTimeInMillis() / 1000));
            packageParams.put("sign", WxPayUtils.createSign("UTF-8", packageParams));
            log.info("代扣申请扣款<<packageParams>>{}", packageParams);
            String result = CommonUtil.requestWithCert(PAPPAYAPPLY_URL,packageParams ,5000,5000);
            log.info("+++++++代扣申请扣款结果返回++++++++{}", result);
            return WxPayUtils.doXMLParse(result);
        } catch (Exception e) {
            log.error("代扣申请扣款报错=={}",e);
        }
        return null;
    }

    /**
     * contract_state：协议状态，枚举值： 0：已签约 1：未签约 9：签约进行中
     * @param contractId
     * @return
     */
    @Override
    public Map<String, String> queryContract(String contractId) {
        try {
            MyConfig config = new MyConfig();
            SortedMap<String, String> packageParams = new TreeMap<>();
            packageParams.put("appid", config.getProAppID());
            packageParams.put("mch_id", config.getMchID());
            packageParams.put("contract_id", contractId); //委托代扣签约成功后由微信返回的委托代扣协议id，选择contract_id查询
            packageParams.put("version", "1.0"); //版本号 固定值1.0
            packageParams.put("sign", WxPayUtils.createSign("UTF-8", packageParams));
            log.info("签约查询<<packageParams>>{}", packageParams);
            String result = CommonUtil.requestWithCert(QUERY_PREENTRUST_URL,packageParams ,5000,5000);
            log.info("+++++++签约查询结果返回++++++++{}", result);
            return WxPayUtils.doXMLParse(result);
        } catch (Exception e) {
            log.error("签约查询结果报错=={}",e);
        }
        return null;
    }

    @Override
    public Map<String, String> deleteContract(String contractId) {
        try {
            MyConfig config = new MyConfig();
            SortedMap<String, String> packageParams = new TreeMap<>();
            packageParams.put("appid", config.getProAppID());
            packageParams.put("mch_id", config.getMchID());
            packageParams.put("contract_id", contractId); //委托代扣签约成功后由微信返回的委托代扣协议id，选择contract_id查询
            packageParams.put("contract_termination_remark", "签约信息有误，需重新签约"); //解约原因的备注说明，如：签约信息有误，须重新签约
            packageParams.put("version", "1.0"); //版本号 固定值1.0
            packageParams.put("sign", WxPayUtils.createSign("UTF-8", packageParams));
            log.info("申请解约<<packageParams>>{}", packageParams);
            String result = CommonUtil.requestWithCert(DELETECONTRACT_URL,packageParams ,5000,5000);
            log.info("+++++++申请解约结果返回++++++++{}", result);
            return WxPayUtils.doXMLParse(result);
        } catch (Exception e) {
            log.error("申请解约结果报错=={}",e);
        }
        return null;
    }

    /**
     * 订单号查询
     * @param outTradeNo
     * @return
     */
    @Override
    public Map<String, String> papOrderQuery(String outTradeNo) {
        try {
            MyConfig config = new MyConfig();
            SortedMap<String, String> packageParams = new TreeMap<>();
            packageParams.put("appid", config.getProAppID());
            packageParams.put("mch_id", config.getMchID());
            packageParams.put("out_trade_no", outTradeNo); //单号
            packageParams.put("nonce_str", WxPayUtils.getRandomStringByLength(19));
            packageParams.put("sign", WxPayUtils.createSign("UTF-8", packageParams));
            log.info("签约查询<<packageParams>>{}", packageParams);
            String result = CommonUtil.requestWithCert(PAPORDERQUERY_URL,packageParams ,5000,5000);
            log.info("+++++++订单查询结果返回++++++++{}", result);
            return WxPayUtils.doXMLParse(result);
        } catch (Exception e) {
            log.error("订单查询结果报错=={}",e);
        }
        return null;
    }

    @Override
    public Map<String, String> papRefundApply(String out_trade_no, String transaction_id, String out_refund_no, Integer total_fee, Integer refund_fee, String refund_desc) {
        try {
            MyConfig config = new MyConfig();
            SortedMap<String, String> packageParams = new TreeMap<>();
            packageParams.put("appid", config.getProAppID());
            packageParams.put("mch_id", config.getMchID());
            packageParams.put("nonce_str", WxPayUtils.getRandomStringByLength(19));
            if(StringUtils.isNotBlank(transaction_id))packageParams.put("transaction_id", transaction_id); //单号
            if(StringUtils.isNotBlank(out_trade_no))packageParams.put("out_trade_no", out_trade_no); //单号
            packageParams.put("out_refund_no", out_refund_no); //商户系统内部的退款单号，商户系统内部唯一，只能是数字、大小写字母_-|*@ ，同一退款单号多次请求只退一笔。
            packageParams.put("total_fee", new BigDecimal(total_fee).multiply(new BigDecimal(100)).setScale(0).toPlainString()); //订单总金额，单位为分，只能为整数，
            packageParams.put("refund_fee", new BigDecimal(refund_fee).multiply(new BigDecimal(100)).setScale(0).toPlainString()); //退款总金额，订单总金额，单位为分，只能为整数
            packageParams.put("refund_desc", refund_desc); //若商户传入，会在下发给用户的退款消息中体现退款原因
            packageParams.put("sign", WxPayUtils.createSign("UTF-8", packageParams));
            log.info("自动续费代扣--退款<<packageParams>>{}", packageParams);
            String result = CommonUtil.requestWithCert(PAPORDERFUND_URL,packageParams ,5000,5000);
            log.info("+++++++自动续费退款结果返回++++++++{}", result);
            return WxPayUtils.doXMLParse(result);
        } catch (Exception e) {
            log.error("自动续费退款结果报错=={}",e);
        }
        return null;
    }

    /**
     * 扣款申请-装配
     * @param money
     * @param orderNo
     * @return
     */
    @Override
    public R papPayApplyStart(BigDecimal money, String orderNo) {
        CardOrder cardOrder = cardOrderMapper.selectByOrderNo(orderNo);
        UserInfo userInfo = userInfoMapper.selectByPrimaryKey(cardOrder.getUserId());
        //查询是否已签约
        if (userInfo.getWtState() != 1) { //签约状态： 0：无签约  1：已签约 2：已解约
            return R.reError("该用户尚未签约成功代扣协议，无法正常发起代扣");
        }
        //发起代扣
        PapPayApplyVo papPayApply = new PapPayApplyVo();
        papPayApply.setContractId(userInfo.getContractId());
        papPayApply.setOutTradeNo(orderNo);
        papPayApply.setTotalFee(money.multiply(new BigDecimal("100")).intValue());
        /*StoreAddress storeAddress = storeAddressMapper.selectByPrimaryKey(cardOrder.getStoreAddressId());
        if (storeAddress != null) {//地址信息
            papPayApply.setStoreId(storeAddress.getStoreAddrId());
            papPayApply.setStoreName(storeAddress.getStoreName());
            papPayApply.setStoreAddress(storeAddress.getStoreAddrDetail());
        }*/
        //发起扣款申请
        Map<String, String> result = papPayApply(papPayApply);
        if(result != null && result.get("return_code").equals("SUCCESS") && result.get("result_code").equals("SUCCESS")){
            return R.reOk("申请扣款成功");
        }else {
            return R.reError("申请扣款失败");
        }
    }

	/**
	 * 基础参数
	 * @param packageParams
	 */
	private void commonParams(SortedMap<Object, Object> packageParams, MyConfig config) {
		String currTime = PayCommonUtil.getCurrTime();
		String strTime = currTime.substring(8);
		String strRandom = PayCommonUtil.buildRandom(4) + "";
		String nonceStr = strTime + strRandom;
		packageParams.put("appid", config.getProAppID());
		packageParams.put("mch_id", config.getMchID());
		packageParams.put("nonce_str", nonceStr);
	}

    @Override
	public Map<String,Object> doPay(Map<String, Object> product, HttpServletRequest request) throws Exception {
		if (product == null || request == null) {
			throw new Exception("微信支付参数缺失");
		}
		String orderNo = valueOf(product.get("orderNo"));
		String openId = valueOf(product.get("openId"));
		String body = valueOf(product.get("body"));
		if (!isValidWechatOrderNo(orderNo)) {
			throw new Exception("微信支付订单号不合法");
		}
		if (StringUtils.isBlank(openId)) {
			throw new Exception("会员微信身份缺失，请重新登录后再试");
		}
		if (StringUtils.isBlank(body)) {
			body = "矢历运动";
		}
		BigDecimal totalFee = CommonUtil.tryToBigDecimal(valueOf(product.get("totalFee")));
		if (totalFee.compareTo(BigDecimal.ZERO) <= 0) {
			throw new Exception("微信支付金额必须大于0元");
		}
		String amount;
		try {
			amount = totalFee.movePointRight(2).setScale(0, RoundingMode.UNNECESSARY).toPlainString();
		} catch (ArithmeticException e) {
			throw new Exception("微信支付金额最多保留两位小数");
		}

		MyConfig config = new MyConfig();
		SortedMap<Object, Object> packageParams = new TreeMap<Object, Object>();
		commonParams(packageParams, config);
		packageParams.put("body", body);
		packageParams.put("out_trade_no", orderNo);
		packageParams.put("total_fee", amount);
		packageParams.put("spbill_create_ip", clientIp(request));
		packageParams.put("notify_url", NOTIFY_PROPAY_URL);
		packageParams.put("trade_type", "JSAPI");
		packageParams.put("openid", openId);
		packageParams.put("sign", PayCommonUtil.createSign("UTF-8", packageParams, config.getKey()));

		Map<String, String> responseMap;
		try {
			String requestXml = PayCommonUtil.getRequestXml(packageParams);
			String responseXml = HttpRequest.postDataSSL(MyConfig.UNIFIED_ORDER_URL, requestXml);
			responseMap = WxPayUtils.doXMLParse(responseXml);
		} catch (Exception e) {
			log.error("微信统一下单请求异常 orderNo={}", orderNo, e);
			throw new Exception("微信统一下单请求失败，请稍后重试", e);
		}
		validateSignedWechatResponse(responseMap, config, "微信统一下单");
		if (!"SUCCESS".equals(responseMap.get("result_code"))) {
			String errCode = responseMap.get("err_code");
			log.warn("微信统一下单业务失败 orderNo={},errCode={}", orderNo, errCode);
			if ("ORDERPAID".equals(errCode)) {
				throw new Exception("该订单已支付，请刷新支付状态");
			}
			throw new Exception("微信统一下单失败" + errorCodeSuffix(errCode));
		}
		String prepayId = responseMap.get("prepay_id");
		if (StringUtils.isBlank(prepayId)) {
			throw new Exception("微信统一下单未返回 prepay_id");
		}

		String packages = "prepay_id=" + prepayId;
		String timestamp = PayCommonUtil.getTimestamp();
		String nonceStr = packageParams.get("nonce_str").toString();
		SortedMap<Object, Object> finalPackage = new TreeMap<Object, Object>();
		finalPackage.put("appId", config.getProAppID());
		finalPackage.put("timeStamp", timestamp);
		finalPackage.put("nonceStr", nonceStr);
		finalPackage.put("package", packages);
		finalPackage.put("signType", "MD5");
		String paySign = PayCommonUtil.createSign("UTF-8", finalPackage, config.getKey());

		Map<String,Object> result = new HashMap<String, Object>();
		result.put("appId", config.getProAppID());
		result.put("nonceStr", nonceStr);
		result.put("signType", "MD5");
		result.put("package", packages);
		result.put("paySign", paySign);
		result.put("timeStamp", timestamp);
		log.info("微信统一下单成功 orderNo={}", orderNo);
		return result;
	}

	@Override
	public Map<String, String> queryPayOrder(String outTradeNo) {
		return requestPayOrder(MyConfig.CHECK_ORDER_URL, outTradeNo, "微信支付订单查询");
	}

	@Override
	public Map<String, String> closePayOrder(String outTradeNo) {
		return requestPayOrder(MyConfig.CLOSE_ORDER_URL, outTradeNo, "微信支付订单关闭");
	}

	@Override
	public int updateCardOrderPay(String orderNo, BigDecimal amount, String transactionId) {
		try {
			int rows = cardOrderService.updateCardOrder(orderNo, amount, transactionId, ConfigConstant.WXPAY, 0);
			if (rows > 0) {
				incomePayDetailService.saveIncomePayDetail(orderNo, transactionId, amount, ConfigConstant.WXPAY);
			}
			return rows;
		} catch (ParseException e) {
			throw new RRException("健身卡支付订单处理失败,orderNo=" + orderNo, e);
		}
	}

	/**
	 * 普通支付查单/关单共用请求。响应必须先验签、再校验 appid/mch_id，业务层才可使用。
	 */
	private Map<String, String> requestPayOrder(String url, String outTradeNo, String action) {
		if (!isValidWechatOrderNo(outTradeNo)) {
			throw new RRException("微信支付订单号不合法");
		}
		try {
			MyConfig config = new MyConfig();
			SortedMap<Object, Object> params = new TreeMap<Object, Object>();
			commonParams(params, config);
			params.put("out_trade_no", outTradeNo);
			params.put("sign", PayCommonUtil.createSign("UTF-8", params, config.getKey()));
			String responseXml = HttpRequest.postDataSSL(url, PayCommonUtil.getRequestXml(params));
			Map<String, String> responseMap = WxPayUtils.doXMLParse(responseXml);
			validateSignedWechatResponse(responseMap, config, action);
			String responseOrderNo = responseMap.get("out_trade_no");
			if (StringUtils.isNotBlank(responseOrderNo) && !outTradeNo.equals(responseOrderNo)) {
				throw new RRException(action + "返回订单号不一致");
			}
			log.info("{}完成 orderNo={},resultCode={},tradeState={}", action, outTradeNo,
					responseMap.get("result_code"), responseMap.get("trade_state"));
			return responseMap;
		} catch (RRException e) {
			throw e;
		} catch (Exception e) {
			log.error("{}异常 orderNo={}", action, outTradeNo, e);
			throw new RRException(action + "失败，请稍后重试", e);
		}
	}

	/** 微信 V2 响应验签及商户身份校验，防止伪造或串商户响应进入资金链路。 */
	private void validateSignedWechatResponse(Map<String, String> responseMap, MyConfig config, String action)
			throws Exception {
		if (responseMap == null || responseMap.isEmpty()) {
			throw new Exception(action + "返回为空");
		}
		if (!"SUCCESS".equals(responseMap.get("return_code"))) {
			throw new Exception(action + "通信失败");
		}
		if (!WXPayUtil.isSignatureValid(responseMap, config.getKey())) {
			throw new Exception(action + "响应验签失败");
		}
		if (!config.getProAppID().equals(responseMap.get("appid"))
				|| !config.getMchID().equals(responseMap.get("mch_id"))) {
			throw new Exception(action + "商户身份校验失败");
		}
	}

	private String valueOf(Object value) {
		return value == null ? null : String.valueOf(value).trim();
	}

	private boolean isValidWechatOrderNo(String orderNo) {
		return StringUtils.isNotBlank(orderNo) && orderNo.matches("[0-9A-Za-z_@*|\\-]{6,32}");
	}

	/** 多级代理可能产生逗号分隔的 X-Forwarded-For，微信只接收单个终端IP。 */
	private String clientIp(HttpServletRequest request) {
		String ip = IPUtils.getIpAddr(request);
		if (StringUtils.isBlank(ip)) {
			return "127.0.0.1";
		}
		int comma = ip.indexOf(',');
		return (comma > 0 ? ip.substring(0, comma) : ip).trim();
	}

	private String errorCodeSuffix(String errCode) {
		return StringUtils.isBlank(errCode) ? "" : "（" + errCode + "）";
	}

    @Override
    public Map<String, String> parseResult(HttpServletRequest request) throws IOException, JDOMException {
        try (InputStream inStream = request.getInputStream();
             ByteArrayOutputStream outSteam = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[1024];
            int len;
            while ((len = inStream.read(buffer)) != -1) {
                if (outSteam.size() + len > 64 * 1024) {
                    throw new IOException("微信回调报文过大");
                }
                outSteam.write(buffer, 0, len);
            }
            String result = new String(outSteam.toByteArray(), "utf-8");
            return WxPayUtils.doXMLParse(result);
        }

    }

}
