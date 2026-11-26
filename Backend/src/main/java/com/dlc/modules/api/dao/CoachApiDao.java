package com.dlc.modules.api.dao;

import com.dlc.modules.api.entity.PtCoachOption;
import com.dlc.modules.api.vo.PtScheduleWindowVo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;

/**
 * 私教教练会员端只读浏览 Dao（可约教练计算 + 排班读取）
 *
 * @author claude
 */
@Mapper
@Repository
public interface CoachApiDao {

    /** 商品销售人范围与预约门店、排班无关。 */
    List<PtCoachOption> queryProductSalespeople(@Param("productId") Long productId);

    int countProductSalesperson(@Param("productId") Long productId, @Param("coachId") Long coachId);

    /** 门店私教展示查询，仅返回公开展示字段。 */
    List<PtCoachOption> queryStoreCoaches(@Param("storeId") Long storeId,
                                         @Param("offset") Integer offset,
                                         @Param("limit") Integer limit);

    int countStoreCoaches(@Param("storeId") Long storeId);

    /** 按当前门店校验并查询私教公开详情。 */
    Map<String, Object> queryStoreCoachDetail(@Param("coachId") Long coachId,
                                              @Param("storeId") Long storeId);

    /** 教练详情中的门店课程，不绑定在线聊天或视频能力。 */
    List<Map<String, Object>> queryCoachProfileCourses(@Param("storeId") Long storeId);

    /** 当前门店下教练每周可授课时间。 */
    List<Map<String, Object>> queryCoachProfileSchedules(@Param("coachId") Long coachId,
                                                         @Param("storeId") Long storeId);

    /** 教练全部公开评价，按时间倒序分页。 */
    List<Map<String, Object>> queryCoachProfileComments(@Param("coachId") Long coachId,
                                                        @Param("offset") int offset,
                                                        @Param("limit") int limit);

    int countCoachProfileComments(@Param("coachId") Long coachId);


    /**
     * 需求 8.3 交集：商品适用门店 ∩ 教练所属门店 ∩ 教练正常状态 ∩ 教练有排班。
     */
    List<PtCoachOption> queryBookableCoaches(@Param("productId") Long productId,
                                             @Param("storeId") Long storeId);

    /** 校验授课教练可预约该商品；storeId 为空时查询商品全部适用门店 */
    int countBookableCoach(@Param("productId") Long productId,
                           @Param("storeId") Long storeId,
                           @Param("coachId") Long coachId);

    /** 教练在某门店某星期的启用排班窗口 */
    List<PtScheduleWindowVo> queryEnabledSchedule(@Param("coachId") Long coachId, @Param("storeId") Long storeId,
                                                  @Param("weekday") Integer weekday);

    /** 商品适用门店ID集合，用于校验前端传入 storeId 合法性 */
    List<Long> queryProductStoreIds(Long productId);

    /** 教练所属门店ID集合，用于校验前端传入 storeId 合法性 */
    List<Long> queryCoachStoreIds(Long coachId);

    /** 会员预约选定教练后可选门店：商品适用门店与教练所属门店交集，不按排班过滤 */
    List<Map<String, Object>> queryBookingStores(@Param("productId") Long productId,
                                                 @Param("coachId") Long coachId);

    /** 教练端排班表单可选门店（ID 统一为 store_address.storeAddrId） */
    List<Map<String, Object>> queryCoachStores(Long coachId);

    /** 根据登录会员账号查询已绑定且状态正常的私教身份 */
    Map<String, Object> queryBoundCoachByUserId(@Param("userId") Long userId);

    /** 教练首页三项统计：本月已上课时、未来待上课时、本月已完成课程产生的预计课时费 */
    Map<String, Object> queryCoachHomeStats(@Param("coachId") Long coachId);

    /** 普通私教负责的会员，按默认或额外服务人员归属并按会员聚合。 */
    List<Map<String, Object>> queryCoachMembers(@Param("coachId") Long coachId,
                                                @Param("keyword") String keyword,
                                                @Param("status") String status,
                                                @Param("memberId") Long memberId,
                                                @Param("offset") Integer offset,
                                                @Param("limit") Integer limit);

    int countCoachMembers(@Param("coachId") Long coachId,
                          @Param("keyword") String keyword,
                          @Param("status") String status,
                          @Param("memberId") Long memberId);

    /** 校验会员当前是否仍由该教练服务。 */
    int countCoachMemberOwnership(@Param("coachId") Long coachId,
                                  @Param("memberId") Long memberId);

    /** 教练代约前的权益级授权，不能只凭会员归属扩大到其他未分配课程。 */
    int countCoachBenefitAccess(@Param("coachId") Long coachId,
                                @Param("benefitId") Long benefitId);

    /** 保存或覆盖当前教练对会员的专属称呼。 */
    int saveCoachMemberAlias(@Param("coachId") Long coachId,
                             @Param("memberId") Long memberId,
                             @Param("aliasName") String aliasName);

    /** 清除当前教练对会员的专属称呼。 */
    int clearCoachMemberAlias(@Param("coachId") Long coachId,
                              @Param("memberId") Long memberId);

    /** 批量查询本页会员在当前教练名下的全部权益，避免逐会员查询。 */
    List<Map<String, Object>> queryCoachMemberBenefits(@Param("coachId") Long coachId,
                                                        @Param("memberIds") List<Long> memberIds);

    /** 私教收入汇总；仅统计 PT_LESSON_ / PT_SALE_ 流水，避免混入旧 coach 域同 ID 数据 */
    Map<String, Object> queryCoachIncomeSummary(@Param("coachId") Long coachId,
                                                 @Param("monthStart") String monthStart,
                                                 @Param("nextMonthStart") String nextMonthStart);

    /** 私教收入明细分页；type=lesson/sale/null，按月份范围过滤。 */
    List<Map<String, Object>> queryCoachIncomeList(@Param("coachId") Long coachId,
                                                   @Param("type") String type,
                                                   @Param("monthStart") String monthStart,
                                                   @Param("nextMonthStart") String nextMonthStart,
                                                   @Param("offset") Integer offset,
                                                   @Param("limit") Integer limit);

    int countCoachIncome(@Param("coachId") Long coachId,
                         @Param("type") String type,
                         @Param("monthStart") String monthStart,
                         @Param("nextMonthStart") String nextMonthStart);
}
