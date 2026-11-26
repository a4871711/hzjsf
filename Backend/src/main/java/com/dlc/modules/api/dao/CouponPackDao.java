package com.dlc.modules.api.dao;

import com.dlc.modules.api.entity.CouponPack;
import com.dlc.modules.api.entity.CouponPackItem;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Map;

@Mapper
@Repository
public interface CouponPackDao {
    List<CouponPack> list(Map<String, Object> params);
    int count(Map<String, Object> params);
    CouponPack find(@Param("id") Long id);
    CouponPack lock(@Param("id") Long id);
    List<CouponPackItem> items(@Param("ids") List<Long> ids);
    List<CouponPackItem> options(@Param("keyword") String keyword);
    List<CouponPackItem> sysOptions(@Param("keyword") String keyword);
    com.dlc.modules.sys.entity.SysCouponEntity lockSysCoupon(@Param("id") Long id);
    int save(CouponPack pack);
    int update(CouponPack pack);
    int changeStatus(@Param("id") Long id, @Param("status") Integer status);
    int delete(@Param("id") Long id);
    int countOrders(@Param("id") Long id);
    int countReferences(@Param("couponId") Long couponId);
    int clearItems(@Param("id") Long id);
    int saveItem(@Param("packId") Long packId, @Param("item") CouponPackItem item);
}
