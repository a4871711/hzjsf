package com.dlc.modules.sys.dao;

import com.dlc.modules.sys.entity.MkCouponProductRelEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * 优惠券指定商品关联 Dao（mk_coupon_product_rel）
 *
 * @author claude
 */
@Mapper
@Repository
public interface MkCouponProductRelDao extends BaseDao<MkCouponProductRelEntity> {

    int deleteByCouponId(Long couponId);

    /** 按业务类型回填指定商品，避免私教商品与会员卡 ID 相同导致混淆。 */
    List<Long> queryProductIds(@Param("couponId") Long couponId,
                               @Param("bizType") Integer bizType);
}
