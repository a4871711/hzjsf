package com.dlc.modules.api.service.impl;

import com.dlc.common.exception.RRException;
import com.dlc.modules.api.dao.PrivateSettlementDao;
import com.dlc.modules.api.dao.PtMemberPrivateBenefitDao;
import com.dlc.modules.api.dao.PtPrivateOrderDao;
import com.dlc.modules.api.entity.PtMemberPrivateBenefitEntity;
import com.dlc.modules.api.entity.PtPrivateAppointmentEntity;
import com.dlc.modules.api.entity.PtPrivateOrderEntity;
import com.dlc.modules.api.entity.PtProduct;
import com.dlc.modules.api.service.IncomePayDetailService;
import com.dlc.modules.api.service.MemberPrivateBenefitService;
import com.dlc.modules.api.service.PrivateSettlementService;
import com.dlc.modules.sys.dao.PtCoachFeeRuleDao;
import com.dlc.modules.sys.dao.PtProductTypeDao;
import com.dlc.modules.sys.dao.SysPrivateOrderDao;
import com.dlc.modules.sys.entity.PtCoachFeeRuleEntity;
import com.dlc.modules.sys.entity.PtProductTypeEntity;
import com.dlc.modules.sys.entity.SysCoachTradeDetailEntity;
import com.dlc.modules.sys.service.SysCoachFeeRuleService;
import com.dlc.modules.sys.service.SysCoachTradeDetailService;
import com.dlc.modules.sys.service.impl.SysCoachFeeRuleServiceImpl;
import com.dlc.modules.sys.service.impl.SysPrivateOrderServiceImpl;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.session.Configuration;
import org.junit.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

import static org.junit.Assert.*;

/**
 * 文档2核心业务闭环测试：
 * 1) 按节闭环结算：增减课时、修改结算金额、末节尾差吸收；
 * 2) 销售提成按结算金额计算（可大于或小于实付金额）；
 * 3) 包月/多周期按结算金额拆分及修改结算金额重算开放周期；
 * 4) 特殊节次套餐（体验服务/特殊节次套餐）ruleType=4 校验与阶梯周期结算（含有效期变更并入最后一周期）。
 */
public class Doc2SettlementAndSpecialPackageTest {

    @Test
    public void closedLoopPerLessonRebalancesWhenLessonsAddedSubtractedAndSettlementAmountEdited() throws Exception {
        PrivateSettlementServiceImpl service = new PrivateSettlementServiceImpl();
        PtPrivateOrderEntity order = new PtPrivateOrderEntity();
        order.setId(10L);
        order.setOrderNo("PT_CLOSED_LOOP");
        order.setSettlementVersion(1);
        order.setSettlementMode(1);
        order.setProductTypeId(2L);
        order.setStoreId(79L);
        order.setLessonCount(4);
        order.setPaidAmount(new BigDecimal("1400.00"));
        order.setSettlementAmount(new BigDecimal("1400.00"));

        PtMemberPrivateBenefitEntity benefit = new PtMemberPrivateBenefitEntity();
        benefit.setId(30L);
        benefit.setRemainingLessons(3);
        benefit.setFrozenLessons(1); // 第1节签课前剩余未完结共 4 节

        PtCoachFeeRuleEntity rule = new PtCoachFeeRuleEntity();
        rule.setCommissionRate(new BigDecimal("40.00"));

        final List<Map<String, Object>> details = new ArrayList<Map<String, Object>>();
        final List<SysCoachTradeDetailEntity> trades = new ArrayList<SysCoachTradeDetailEntity>();

        inject(service, "orderDao", proxy(PtPrivateOrderDao.class, (m, a) -> order));
        inject(service, "benefitDao", proxy(PtMemberPrivateBenefitDao.class, (m, a) -> benefit));
        inject(service, "coachFeeRuleService", proxy(SysCoachFeeRuleService.class, (m, a) -> rule));
        inject(service, "tradeService", proxy(SysCoachTradeDetailService.class, (m, a) -> {
            trades.add((SysCoachTradeDetailEntity) a[0]);
            return null;
        }));
        inject(service, "dao", proxy(PrivateSettlementDao.class, (m, a) -> {
            if ("gradeRate".equals(m)) return new BigDecimal("1.00");
            if ("sumSettledBasis".equals(m)) {
                BigDecimal sum = BigDecimal.ZERO;
                for (Map<String, Object> d : details) {
                    sum = sum.add((BigDecimal) d.get("settledBasis"));
                }
                return sum;
            }
            if ("insertDetail".equals(m)) {
                details.add((Map<String, Object>) a[0]);
                return null;
            }
            throw new AssertionError(m);
        }));

        // 第1节：1400 / 4 = 350，课程140 + 等级3.50 = 143.50
        service.completeLesson(apt(101L, 10L, 30L, "2026-12-01"));
        assertMoney("350.00", details.get(0).get("settledBasis"));
        assertMoney("350.00", details.get(0).get("orderSettledBasisTotal"));
        assertMoney("1050.00", details.get(0).get("orderUnsettledBasis"));
        assertMoney("143.50", trades.get(0).getMoney());

        // 管理员为会员加2节课：剩余未完结由3节变为5节（remaining=4, frozen=1）
        benefit.setRemainingLessons(4);
        benefit.setFrozenLessons(1);
        service.completeLesson(apt(102L, 10L, 30L, "2026-12-02"));
        // 1050 / 5 = 210，课程84 + 等级2.10 = 86.10
        assertMoney("210.00", details.get(1).get("settledBasis"));
        assertMoney("560.00", details.get(1).get("orderSettledBasisTotal"));
        assertMoney("840.00", details.get(1).get("orderUnsettledBasis"));
        assertMoney("86.10", trades.get(1).getMoney());

        // 管理员将结算金额从 1400 调整为 2000（大于商品售卖金额），并减1节课：剩余未完结为3节（remaining=2, frozen=1）
        order.setSettlementAmount(new BigDecimal("2000.00"));
        benefit.setRemainingLessons(2);
        benefit.setFrozenLessons(1);
        service.completeLesson(apt(103L, 10L, 30L, "2026-12-03"));
        // (2000 - 560) = 1440；1440 / 3 = 480；480 * 41% = 196.80
        assertMoney("480.00", details.get(2).get("settledBasis"));
        assertMoney("1040.00", details.get(2).get("orderSettledBasisTotal"));
        assertMoney("960.00", details.get(2).get("orderUnsettledBasis"));
        assertMoney("196.80", trades.get(2).getMoney());

        // 再上倒数第2节和最后1节，验证末节完全清零闭环
        benefit.setRemainingLessons(1);
        benefit.setFrozenLessons(1);
        service.completeLesson(apt(104L, 10L, 30L, "2026-12-04"));
        assertMoney("480.00", details.get(3).get("settledBasis"));
        assertMoney("480.00", details.get(3).get("orderUnsettledBasis"));

        benefit.setRemainingLessons(0);
        benefit.setFrozenLessons(1);
        service.completeLesson(apt(105L, 10L, 30L, "2026-12-05"));
        assertMoney("480.00", details.get(4).get("settledBasis"));
        assertMoney("2000.00", details.get(4).get("orderSettledBasisTotal"));
        assertMoney("0.00", details.get(4).get("orderUnsettledBasis"));
    }

    @Test
    public void lastLessonAbsorbsPennyDriftForExactClosure() throws Exception {
        PrivateSettlementServiceImpl service = new PrivateSettlementServiceImpl();
        PtPrivateOrderEntity order = new PtPrivateOrderEntity();
        order.setId(11L);
        order.setOrderNo("PT_PENNY");
        order.setSettlementVersion(1);
        order.setSettlementMode(1);
        order.setProductTypeId(2L);
        order.setStoreId(79L);
        order.setLessonCount(3);
        order.setPaidAmount(new BigDecimal("100.00"));
        order.setSettlementAmount(new BigDecimal("100.00"));

        PtMemberPrivateBenefitEntity benefit = new PtMemberPrivateBenefitEntity();
        benefit.setId(31L);
        PtCoachFeeRuleEntity rule = new PtCoachFeeRuleEntity();
        rule.setCommissionRate(new BigDecimal("40.00"));
        final List<Map<String, Object>> details = new ArrayList<Map<String, Object>>();

        inject(service, "orderDao", proxy(PtPrivateOrderDao.class, (m, a) -> order));
        inject(service, "benefitDao", proxy(PtMemberPrivateBenefitDao.class, (m, a) -> benefit));
        inject(service, "coachFeeRuleService", proxy(SysCoachFeeRuleService.class, (m, a) -> rule));
        inject(service, "tradeService", proxy(SysCoachTradeDetailService.class, (m, a) -> null));
        inject(service, "dao", proxy(PrivateSettlementDao.class, (m, a) -> {
            if ("gradeRate".equals(m)) return BigDecimal.ZERO;
            if ("sumSettledBasis".equals(m)) {
                BigDecimal sum = BigDecimal.ZERO;
                for (Map<String, Object> d : details) sum = sum.add((BigDecimal) d.get("settledBasis"));
                return sum;
            }
            if ("insertDetail".equals(m)) { details.add((Map<String, Object>) a[0]); return null; }
            throw new AssertionError(m);
        }));

        benefit.setRemainingLessons(2); benefit.setFrozenLessons(1);
        service.completeLesson(apt(201L, 11L, 31L, "2026-12-01"));
        benefit.setRemainingLessons(1); benefit.setFrozenLessons(1);
        service.completeLesson(apt(202L, 11L, 31L, "2026-12-02"));
        benefit.setRemainingLessons(0); benefit.setFrozenLessons(1);
        service.completeLesson(apt(203L, 11L, 31L, "2026-12-03"));

        assertMoney("100.00", details.get(2).get("orderSettledBasisTotal"));
        assertMoney("0.00", details.get(2).get("orderUnsettledBasis"));
    }

    @Test
    public void salesCommissionUsesOrderSettlementAmount() throws Exception {
        PrivateSettlementServiceImpl service = new PrivateSettlementServiceImpl();
        PtPrivateOrderEntity order = new PtPrivateOrderEntity();
        order.setId(20L);
        order.setOrderNo("PT_SALE_SETTLE_AMT");
        order.setProductTypeId(2L);
        order.setStoreId(79L);
        order.setCoachId(4L);
        order.setPaidAmount(new BigDecimal("1000.00"));
        order.setSettlementAmount(new BigDecimal("1500.00")); // 结算金额大于实付金额

        PtCoachFeeRuleEntity rule = new PtCoachFeeRuleEntity();
        rule.setCommissionRate(new BigDecimal("5.00"));
        final List<SysCoachTradeDetailEntity> trades = new ArrayList<SysCoachTradeDetailEntity>();

        inject(service, "orderDao", proxy(PtPrivateOrderDao.class, (m, a) -> order));
        inject(service, "coachFeeRuleService", proxy(SysCoachFeeRuleService.class, (m, a) -> rule));
        inject(service, "tradeService", proxy(SysCoachTradeDetailService.class, (m, a) -> {
            trades.add((SysCoachTradeDetailEntity) a[0]);
            return null;
        }));
        inject(service, "dao", proxy(PrivateSettlementDao.class, (m, a) -> {
            if ("countTrade".equals(m)) return 0;
            if ("sumSalesIncomeByRate".equals(m)) return BigDecimal.ZERO;
            throw new AssertionError(m);
        }));

        service.settleSales(order, new BigDecimal("1000.00"), null);
        assertEquals(1, trades.size());
        // 1500 * 5% = 75.00，实收原值仍保留 1000.00
        assertMoney("75.00", trades.get(0).getMoney());
        assertMoney("1000.00", trades.get(0).getOrigMoney());
    }

    @Test
    public void syncOpenCycleAmountsSplitsModifiedSettlementAmountAcrossOpenCycles() throws Exception {
        PrivateSettlementServiceImpl service = new PrivateSettlementServiceImpl();
        PtPrivateOrderEntity order = new PtPrivateOrderEntity();
        order.setId(30L);
        order.setSettlementVersion(1);
        order.setSettlementMode(2);
        order.setPaidAmount(new BigDecimal("3000.00"));
        order.setSettlementAmount(new BigDecimal("2400.00")); // 管理员将结算金额修改为 2400

        Map<String, Object> c1 = new LinkedHashMap<String, Object>();
        c1.put("id", 1L); c1.put("cycleNo", 1); c1.put("totalCycles", 2);
        c1.put("amountPercent", new BigDecimal("40")); c1.put("periodAmount", new BigDecimal("1200.00")); c1.put("status", 0);
        Map<String, Object> c2 = new LinkedHashMap<String, Object>();
        c2.put("id", 2L); c2.put("cycleNo", 2); c2.put("totalCycles", 2);
        c2.put("amountPercent", new BigDecimal("60")); c2.put("periodAmount", new BigDecimal("1800.00")); c2.put("status", 0);
        final List<Map<String, Object>> cycles = Arrays.asList(c1, c2);
        final Map<Long, BigDecimal> updated = new LinkedHashMap<Long, BigDecimal>();

        inject(service, "orderDao", proxy(PtPrivateOrderDao.class, (m, a) -> order));
        inject(service, "dao", proxy(PrivateSettlementDao.class, (m, a) -> {
            if ("cycles".equals(m)) return cycles;
            if ("updatePeriodAmount".equals(m)) {
                updated.put((Long) a[0], (BigDecimal) a[1]);
                return null;
            }
            throw new AssertionError(m);
        }));

        service.syncOpenCycleAmounts(30L);
        assertMoney("960.00", updated.get(1L));
        assertMoney("1440.00", updated.get(2L));
        assertMoney("2400.00", updated.get(1L).add(updated.get(2L)));
    }

    @Test
    public void specialPackageRuleValidationOnlyAllowsExperienceAndSpecialTypes() throws Exception {
        SysCoachFeeRuleServiceImpl service = new SysCoachFeeRuleServiceImpl();
        final List<PtCoachFeeRuleEntity> saved = new ArrayList<PtCoachFeeRuleEntity>();
        inject(service, "ptCoachFeeRuleDao", proxy(PtCoachFeeRuleDao.class, (m, a) -> {
            if ("lockCoachForUpdate".equals(m)) return a[0];
            if ("countByUk".equals(m)) return 0;
            if ("save".equals(m)) { saved.add((PtCoachFeeRuleEntity) a[0]); return 1; }
            throw new AssertionError(m);
        }));
        inject(service, "ptProductTypeDao", proxy(PtProductTypeDao.class, (m, a) -> {
            PtProductTypeEntity type = new PtProductTypeEntity();
            type.setId((Long) a[0]);
            type.setDeleted(0);
            return type;
        }));

        String validJson = "[{\"days\":30,\"thresholdLessons\":16,\"inThresholdFee\":25,\"overThresholdFee\":13.5},"
                + "{\"days\":30,\"thresholdLessons\":15,\"inThresholdFee\":24,\"overThresholdFee\":12}]";

        // 选择体验服务(1)和特殊节次套餐(7)都选 -> 允许
        PtCoachFeeRuleEntity both = new PtCoachFeeRuleEntity();
        both.setRuleName("特殊节次阶梯");
        both.setCoachId(4L);
        both.setRuleType(4);
        both.setProductTypeIds(Arrays.asList(1L, 7L));
        both.setSpecialCycleConfig(validJson);
        service.save(both);
        assertEquals(2, saved.size());
        assertMoney("0.00", saved.get(0).getCommissionRate());

        // 选择节次套餐(2) -> 拒绝
        PtCoachFeeRuleEntity wrongType = new PtCoachFeeRuleEntity();
        wrongType.setRuleName("错误类型");
        wrongType.setCoachId(4L);
        wrongType.setRuleType(4);
        wrongType.setProductTypeIds(Collections.singletonList(2L));
        wrongType.setSpecialCycleConfig(validJson);
        try {
            service.save(wrongType);
            fail("特殊节次套餐规则不能选择节次套餐");
        } catch (RRException ex) {
            assertTrue(ex.getMessage().contains("体验服务或特殊节次套餐"));
        }

        // 选择全部类型(空数组 -> 0) -> 拒绝
        PtCoachFeeRuleEntity allType = new PtCoachFeeRuleEntity();
        allType.setRuleName("错误全类型");
        allType.setCoachId(4L);
        allType.setRuleType(4);
        allType.setProductTypeIds(Collections.<Long>emptyList());
        allType.setSpecialCycleConfig(validJson);
        try {
            service.save(allType);
            fail("特殊节次套餐规则不能选择全部类型");
        } catch (RRException ex) {
            assertTrue(ex.getMessage().contains("体验服务或特殊节次套餐"));
        }
    }

    @Test
    public void specialPackageTieredCycleSettlementAndValidityExtensionIntoLastCycle() throws Exception {
        PrivateSettlementServiceImpl service = new PrivateSettlementServiceImpl();
        inject(service, "clock", Clock.fixed(Instant.parse("2026-12-01T02:00:00Z"), ZoneId.of("Asia/Shanghai")));

        PtPrivateOrderEntity order = new PtPrivateOrderEntity();
        order.setId(40L);
        order.setOrderNo("PT_SPECIAL_1");
        order.setSettlementVersion(1);
        order.setSettlementMode(3);
        order.setProductTypeId(7L);
        order.setStoreId(79L);
        order.setLessonCount(60);
        order.setPaidAmount(new BigDecimal("2000.00"));

        PtMemberPrivateBenefitEntity benefit = new PtMemberPrivateBenefitEntity();
        benefit.setId(41L);

        PtCoachFeeRuleEntity rule = new PtCoachFeeRuleEntity();
        rule.setRuleType(4);
        rule.setSpecialCycleConfig(
                "[{\"days\":30,\"thresholdLessons\":16,\"inThresholdFee\":25,\"overThresholdFee\":13.5},"
                        + "{\"days\":30,\"thresholdLessons\":15,\"inThresholdFee\":24,\"overThresholdFee\":12}]");

        final List<Map<String, Object>> details = new ArrayList<Map<String, Object>>();
        final List<SysCoachTradeDetailEntity> trades = new ArrayList<SysCoachTradeDetailEntity>();
        final int[] priorInCycle = new int[]{0};

        inject(service, "orderDao", proxy(PtPrivateOrderDao.class, (m, a) -> order));
        inject(service, "benefitDao", proxy(PtMemberPrivateBenefitDao.class, (m, a) -> benefit));
        inject(service, "coachFeeRuleService", proxy(SysCoachFeeRuleService.class, (m, a) -> {
            assertEquals(Integer.valueOf(4), a[3]);
            return rule;
        }));
        inject(service, "tradeService", proxy(SysCoachTradeDetailService.class, (m, a) -> {
            trades.add((SysCoachTradeDetailEntity) a[0]);
            return null;
        }));
        inject(service, "dao", proxy(PrivateSettlementDao.class, (m, a) -> {
            if ("markSettlementStarted".equals(m)) {
                order.setSettlementStartedAt((Date) a[1]);
                return null;
            }
            if ("countSpecialCycleLessons".equals(m)) return priorInCycle[0];
            if ("insertDetail".equals(m)) { details.add((Map<String, Object>) a[0]); return null; }
            throw new AssertionError(m);
        }));

        // 第1周期（2026-12-01 起 30 天）第1节 -> ¥25.00
        priorInCycle[0] = 0;
        service.completeLesson(apt(301L, 40L, 41L, "2026-12-01"));
        assertMoney("25.00", trades.get(0).getMoney());
        assertEquals(Integer.valueOf(1), details.get(0).get("cycleNo"));
        assertEquals(Integer.valueOf(1), details.get(0).get("cycleLessonSeq"));
        assertEquals(Integer.valueOf(3), details.get(0).get("settlementType"));
        assertEquals("PT_LESSON_301", trades.get(0).getTransactionNumber());

        // 第1周期第17节（超出前16节）-> ¥13.50
        priorInCycle[0] = 16;
        service.completeLesson(apt(302L, 40L, 41L, "2026-12-20"));
        assertMoney("13.50", trades.get(1).getMoney());
        assertEquals(Integer.valueOf(1), details.get(1).get("cycleNo"));
        assertEquals(Integer.valueOf(17), details.get(1).get("cycleLessonSeq"));

        // 第2周期（2026-12-31 起 30 天）第1节 -> ¥24.00
        priorInCycle[0] = 0;
        service.completeLesson(apt(303L, 40L, 41L, "2027-01-05"));
        assertMoney("24.00", trades.get(2).getMoney());
        assertEquals(Integer.valueOf(2), details.get(2).get("cycleNo"));
        assertEquals(Integer.valueOf(1), details.get(2).get("cycleLessonSeq"));

        // 合同有效期发生延长至第95天（2027-03-06），全部并入最后一个结算周期（第2周期），第16节 -> ¥12.00
        priorInCycle[0] = 15;
        service.completeLesson(apt(304L, 40L, 41L, "2027-03-06"));
        assertMoney("12.00", trades.get(3).getMoney());
        assertEquals(Integer.valueOf(2), details.get(3).get("cycleNo"));
        assertEquals(Integer.valueOf(16), details.get(3).get("cycleLessonSeq"));

        // 校验周期定位纯函数：最后周期无上界
        List<SpecialPackageCommissionCalculator.CycleRule> parsed =
                SpecialPackageCommissionCalculator.parseAndValidate(rule.getSpecialCycleConfig());
        SpecialPackageCommissionCalculator.CycleMatch extendedMatch =
                SpecialPackageCommissionCalculator.resolveCycle(
                        LocalDate.of(2026, 12, 1), LocalDate.of(2027, 6, 1), parsed);
        assertEquals(2, extendedMatch.getCycleNo());
        assertNull(extendedMatch.getCycleEnd());
    }

    @Test
    public void manualOrderSupportsBackdatedPurchaseTimeCustomSettlementAmountAndEdit() throws Exception {
        SysPrivateOrderServiceImpl service = new SysPrivateOrderServiceImpl();
        final List<PtPrivateOrderEntity> savedOrders = new ArrayList<PtPrivateOrderEntity>();
        final List<Long> syncedCycleOrderIds = new ArrayList<Long>();
        final BigDecimal[] updatedSettlementAmount = new BigDecimal[1];
        final boolean[] salesCalled = new boolean[1];

        inject(service, "sharedUserInfoMapper", proxy(com.dlc.modules.api.dao.UserInfoMapper.class, (m, a) -> 1L));
        inject(service, "ptPrivateOrderDao", proxy(PtPrivateOrderDao.class, (m, a) -> {
            if ("increaseProductSoldCount".equals(m)) return 1;
            if ("selectGroupBenefitRule".equals(m)) return null;
            return 0;
        }));
        inject(service, "memberPrivateBenefitService", proxy(MemberPrivateBenefitService.class, (m, a) -> null));
        inject(service, "incomePayDetailService", proxy(IncomePayDetailService.class, (m, a) -> 1));
        inject(service, "privateSettlementService", proxy(PrivateSettlementService.class, (m, a) -> {
            if ("snapshot".equals(m)) {
                PtPrivateOrderEntity o = (PtPrivateOrderEntity) a[0];
                o.setSettlementVersion(1);
                o.setSettlementMode(1);
                return null;
            }
            if ("settleSales".equals(m)) {
                salesCalled[0] = true;
                return null;
            }
            if ("syncOpenCycleAmounts".equals(m)) {
                syncedCycleOrderIds.add((Long) a[0]);
                return null;
            }
            return null;
        }));
        inject(service, "sysPrivateOrderDao", proxy(SysPrivateOrderDao.class, (m, a) -> {
            if ("queryMemberSnapshot".equals(m)) {
                Map<String, Object> mem = new HashMap<String, Object>();
                mem.put("id", 100L); mem.put("name", "测试会员"); mem.put("mobile", "13800138000");
                return mem;
            }
            if ("queryProductSnapshot".equals(m)) {
                PtProduct p = new PtProduct();
                p.setId(20L); p.setProductName("8节私教"); p.setProductTypeId(2L); p.setTypeName("节次套餐");
                p.setServiceType(1); p.setLessonCount(8); p.setDurationMinutes(60); p.setValidityDays(90);
                p.setSalePrice(new BigDecimal("1599.00"));
                return p;
            }
            if ("querySingleCoachId".equals(m)) return 4L;
            if ("saveManualOrder".equals(m)) {
                PtPrivateOrderEntity entity = (PtPrivateOrderEntity) a[0];
                entity.setId(88L);
                savedOrders.add(entity);
                return 1;
            }
            if ("queryOrderForDelete".equals(m)) {
                if (Long.valueOf(88L).equals(a[0])) {
                    PtPrivateOrderEntity exist = new PtPrivateOrderEntity();
                    exist.setId(88L); exist.setOrderNo("PT88"); exist.setOrderSource(0);
                    return exist;
                }
                if (Long.valueOf(99L).equals(a[0])) {
                    PtPrivateOrderEntity gift = new PtPrivateOrderEntity();
                    gift.setId(99L); gift.setOrderNo("PT99"); gift.setOrderSource(1);
                    return gift;
                }
                return null;
            }
            if ("updateSettlementAmount".equals(m)) {
                updatedSettlementAmount[0] = (BigDecimal) a[1];
                return 1;
            }
            throw new AssertionError(m);
        }));

        Map<String, Object> params = new HashMap<String, Object>();
        params.put("memberId", 100L);
        params.put("storeId", 79L);
        params.put("productId", 20L);
        params.put("paidAmount", "1599.00");
        params.put("settlementAmount", "1800.00"); // 允许大于商品售卖金额
        params.put("payMethod", 16);
        params.put("purchasedAt", "2026-12-09 10:30:00"); // 过去时间（昨天）

        service.createManual(params, 1L, null);
        assertEquals(1, savedOrders.size());
        assertMoney("1599.00", savedOrders.get(0).getPaidAmount());
        assertMoney("1800.00", savedOrders.get(0).getSettlementAmount());
        assertEquals("2026-12-09 10:30:00", new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(savedOrders.get(0).getPaidAt()));
        assertTrue(salesCalled[0]);

        // 修改结算金额（允许小于商品售卖金额），同步重算开放周期
        service.updateSettlementAmount(88L, new BigDecimal("1200.50"), 1L, null);
        assertMoney("1200.50", updatedSettlementAmount[0]);
        assertEquals(Collections.singletonList(88L), syncedCycleOrderIds);

        // 赠送订单拒绝修改结算金额
        try {
            service.updateSettlementAmount(99L, new BigDecimal("500.00"), 1L, null);
            fail("赠送订单不应允许修改结算金额");
        } catch (RRException ex) {
            assertTrue(ex.getMessage().contains("赠送订单"));
        }
    }

    @Test
    public void allDoc2MyBatisMappersParseCleanly() throws Exception {
        Configuration config = new Configuration();
        List<String> mappers = Arrays.asList(
                "mapper/api/PtPrivateOrderDao.xml",
                "mapper/api/PrivateSettlementDao.xml",
                "mapper/sys/SysPrivateOrderDao.xml",
                "mapper/sys/PtPrivateReportDao.xml",
                "mapper/sys/PtCoachFeeRuleDao.xml",
                "mapper/sys/SysPrivateSettlementDao.xml"
        );
        for (String resource : mappers) {
            try (InputStream in = new ClassPathResource(resource).getInputStream()) {
                new XMLMapperBuilder(in, config, resource, config.getSqlFragments()).parse();
            }
        }
        assertTrue(config.hasStatement("com.dlc.modules.sys.dao.SysPrivateSettlementDao.specialLessonDetails"));
        assertTrue(config.hasStatement("com.dlc.modules.sys.dao.SysPrivateSettlementDao.settledSummary"));
        assertTrue(config.hasStatement("com.dlc.modules.sys.dao.SysPrivateOrderDao.updateSettlementAmount"));
        assertTrue(config.hasStatement("com.dlc.modules.api.dao.PrivateSettlementDao.sumSettledBasis"));
        assertTrue(config.hasStatement("com.dlc.modules.api.dao.PrivateSettlementDao.countSpecialCycleLessons"));
    }

    private PtPrivateAppointmentEntity apt(Long id, Long orderId, Long benefitId, String date) {
        PtPrivateAppointmentEntity a = new PtPrivateAppointmentEntity();
        a.setId(id);
        a.setOrderId(orderId);
        a.setBenefitId(benefitId);
        a.setCoachId(4L);
        a.setStoreId(87L);
        a.setAppointmentDate(date);
        a.setLessonCount(1);
        return a;
    }

    private static void assertMoney(String expected, Object actual) {
        assertNotNull(actual);
        assertEquals(0, new BigDecimal(expected).compareTo((BigDecimal) actual));
    }

    private static void inject(Object target, String name, Object value) throws Exception {
        Field f = target.getClass().getDeclaredField(name);
        f.setAccessible(true);
        f.set(target, value);
    }

    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, Call call) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (p, m, a) -> call.invoke(m.getName(), a));
    }

    private interface Call {
        Object invoke(String method, Object[] args);
    }
}
