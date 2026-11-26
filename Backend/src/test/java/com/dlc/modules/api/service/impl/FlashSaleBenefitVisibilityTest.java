package com.dlc.modules.api.service.impl;

import com.dlc.common.exception.RRException;
import com.dlc.common.utils.CodeAndMsg;
import com.dlc.modules.api.dao.ApiFlashSaleDao;
import com.dlc.modules.api.dao.FitCardMapper;
import com.dlc.modules.api.dao.FriendInviteDao;
import com.dlc.modules.api.entity.FitCard;
import com.dlc.modules.api.service.VipBenefitService;
import com.dlc.modules.api.vo.UserInfoVo;
import org.junit.Test;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;
import static org.junit.Assume.assumeTrue;

/** 秒杀权益会员卡公开展示，但无匹配权益时仍须在下单入口拦截。 */
public class FlashSaleBenefitVisibilityTest {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Test
    public void shouldShowOngoingBenefitCardWithoutUserContext() throws Exception {
        LocalDateTime now = LocalDateTime.now();
        Map<String, Object> row = benefitCardRow();
        row.put("startTime", now.minusHours(1).format(TIME_FORMAT));
        row.put("endTime", now.plusHours(1).format(TIME_FORMAT));

        assertCardStatus(row, Collections.emptyList(), "ongoing");
    }

    @Test
    public void shouldShowPreheatBenefitCardWithoutUserContext() throws Exception {
        LocalDateTime now = LocalDateTime.now();
        Map<String, Object> row = benefitCardRow();
        row.put("startTime", now.plusMinutes(10).format(TIME_FORMAT));
        row.put("endTime", now.plusHours(1).format(TIME_FORMAT));
        row.put("countdownEnabled", 1);
        row.put("countdownMinutes", 15);

        assertCardStatus(row, Collections.emptyList(), "preheat");
    }

    @Test
    public void shouldShowCyclicBenefitCardWithoutUserContext() throws Exception {
        LocalDateTime now = LocalDateTime.now();
        // 每日时段精确到分钟，避开 23:59 时段已经结束的边界。
        assumeTrue(now.getHour() != 23 || now.getMinute() < 58);
        Map<String, Object> row = benefitCardRow();
        row.put("deliveryType", 2);
        row.put("activityStartDate", now.toLocalDate().minusDays(1).toString());
        row.put("activityEndDate", now.toLocalDate().plusDays(1).toString());
        row.put("weekDays", "1,2,3,4,5,6,7");
        Map<String, Object> slot = new HashMap<>();
        slot.put("startHm", "00:00");
        slot.put("endHm", "23:59");

        assertCardStatus(row, Collections.singletonList(slot), "ongoing");
    }

    @Test
    public void shouldRequireBenefitWhenBuyingVisibleFlashCard() throws Exception {
        assertPurchaseRequiresBenefit(true);
    }

    @Test
    public void shouldStillRequireBenefitForOrdinaryPurchase() throws Exception {
        assertPurchaseRequiresBenefit(false);
    }

    private Map<String, Object> benefitCardRow() {
        Map<String, Object> row = new HashMap<>();
        row.put("activityId", 11L);
        row.put("productId", 107L);
        row.put("bizType", 2);
        row.put("cardNature", 1);
        row.put("deliveryType", 1);
        row.put("stockMode", 2);
        row.put("activityStock", 100);
        row.put("soldCount", 0);
        return row;
    }

    private void assertCardStatus(Map<String, Object> row, List<Map<String, Object>> slots,
                                  String status) throws Exception {
        ApiFlashSaleServiceImpl service = new ApiFlashSaleServiceImpl();
        inject(service, "apiFlashSaleDao", proxy(ApiFlashSaleDao.class, (object, method, args) -> {
            if ("queryCurrentProductCards".equals(method.getName())) {
                assertEquals(Long.valueOf(87L), args[0]);
                return Collections.singletonList(row);
            }
            if ("queryTimeSlots".equals(method.getName())) {
                return slots;
            }
            throw new AssertionError("意外的秒杀查询：" + method.getName());
        }));

        List<Map<String, Object>> cards = service.queryCurrentCards(87L);
        assertEquals(1, cards.size());
        assertEquals(Long.valueOf(107L), cards.get(0).get("productId"));
        assertEquals(status, cards.get(0).get("status"));
    }

    private void assertPurchaseRequiresBenefit(boolean flashSale) throws Exception {
        CardOrderServiceImpl service = new CardOrderServiceImpl();
        inject(service, "friendInviteDao", proxy(FriendInviteDao.class, (object, method, args) -> {
            if ("lockMemberActivities".equals(method.getName())) {
                return Collections.emptyList();
            }
            throw new AssertionError("不应在权益校验前处理邀请奖励");
        }));
        FitCard fitCard = new FitCard();
        fitCard.setCardNature(1);
        inject(service, "fitCardMapper", proxy(FitCardMapper.class, (object, method, args) -> {
            if ("getFitCardInfo".equals(method.getName())) {
                assertEquals(Long.valueOf(107L), args[0]);
                return fitCard;
            }
            throw new AssertionError("不应在权益校验失败后继续处理会员卡");
        }));
        inject(service, "vipBenefitService", proxy(VipBenefitService.class, (object, method, args) -> {
            if ("hasValidBenefitForFitCard".equals(method.getName())) {
                assertEquals(Long.valueOf(123L), args[0]);
                assertEquals(Long.valueOf(107L), args[1]);
                return false;
            }
            throw new AssertionError("意外的权益查询：" + method.getName());
        }));
        UserInfoVo user = new UserInfoVo();
        user.setUserId(123L);
        Map<String, Object> params = new HashMap<>();
        params.put("fitCardId", 107L);
        if (flashSale) {
            params.put("flashSaleActivityId", 11L);
        }

        try {
            service.createFitCardOrder(user, params, 0);
            fail("无匹配权益时必须阻止下单");
        } catch (RRException expected) {
            assertEquals(CodeAndMsg.ERROR_FIT_CARD_NEED_BENEFIT.getCode().intValue(), expected.getCode());
            assertEquals("请先购买权益卡后再购买该会员卡", expected.getMessage());
        }
    }

    private <T> T proxy(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler));
    }

    private void inject(Object target, String name, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }
}
