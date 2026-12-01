package com.dlc.modules.sys.dao;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;

/**
 * 私教预约记录后台 Dao(pt_private_appointment,第15步)。
 * finish/cancel/coachBook 写操作委托 api 侧 PrivateAppointmentService 三态机;
 * 后台备注是独立展示信息，由本 Dao 按门店权限更新。
 * 对应 mapper/sys/SysPrivateAppointmentDao.xml(sys 目录热刷新)。
 *
 * @author claude
 */
@Mapper
@Repository
public interface SysPrivateAppointmentDao {

    /** 分页列表:联会员/教练/商品/门店/权益编号;门店隔离 storeIds 空=超管不过滤 */
    List<Map<String, Object>> queryList(Map<String, Object> params);

    int queryTotal(Map<String, Object> params);

    /** 顶部统计卡:待上课/已完成/已取消/爽约数量(沿用除 appointmentStatus 外的筛选) */
    Map<String, Object> queryStat(Map<String, Object> params);

    /** 详情(含会员/教练/权益编号);storeIds 过滤在 SQL 内收口,越权/不存在返回 null → 404 */
    Map<String, Object> queryDetail(@Param("id") Long id, @Param("storeIds") String storeIds);

    /** 门店范围内预约判存(finish/cancel 前越权校验):0=不存在或不在管辖门店 → 404 */
    int countInScope(@Param("id") Long id, @Param("storeIds") String storeIds);

    /** 保存或清空后台预约备注;SQL 再次带上门店范围，避免绕过数据权限。 */
    int updateRemark(@Param("id") Long id,
                     @Param("remark") String remark,
                     @Param("operatorId") Long operatorId,
                     @Param("storeIds") String storeIds);

    /** 教练是否在管辖门店范围内(coachBook 前越权校验):storeIds 空=超管放行 */
    int countCoachInScope(@Param("coachId") Long coachId, @Param("storeIds") String storeIds);

    /** 代预约教练候选:按姓名/手机号/ID搜索,且只返回启用及管辖门店内的教练 */
    List<Map<String, Object>> queryCoachOptions(@Param("keyword") String keyword,
                                                @Param("storeIds") String storeIds);

    /** 管理员权限范围内（及可选门店下）的启用教练列表 */
    List<Map<String, Object>> queryCoaches(@Param("storeId") Long storeId,
                                           @Param("storeIds") String storeIds);

    /**
     * 代预约会员候选:按姓名/手机号/ID搜索,按管理员门店隔离;
     * 选择教练后按可用权益和可预约门店筛选，不依赖会员当前门店。
     */
    List<Map<String, Object>> queryMemberOptions(@Param("keyword") String keyword,
                                                 @Param("storeIds") String storeIds,
                                                 @Param("coachId") Long coachId);

    /**
     * 代预约商品候选:教练、商品门店、教练排班取交集;
     * memberId 非空时再限定会员可用权益。
     */
    List<Map<String, Object>> queryProductOptions(@Param("coachId") Long coachId,
                                                  @Param("memberId") Long memberId,
                                                  @Param("storeIds") String storeIds);
}
