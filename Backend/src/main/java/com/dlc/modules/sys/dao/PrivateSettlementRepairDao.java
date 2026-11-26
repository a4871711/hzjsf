package com.dlc.modules.sys.dao;

import java.util.List;
import java.util.Map;
import java.math.BigDecimal;
import com.dlc.modules.sys.entity.PtCoachFeeRuleEntity;
import org.apache.ibatis.annotations.Param;

public interface PrivateSettlementRepairDao {
    List<Long> detailCandidates(Map<String,Object> params);
    List<Long> salesCandidates(Map<String,Object> params);
    Map<String,Object> detail(Map<String,Object> params);
    Map<String,Object> sale(Map<String,Object> params);
    Long lockOrder(@Param("id") Long id);
    Long lockCoach(@Param("id") Long id);
    Map<String,Object> lockDetail(Map<String,Object> params);
    Map<String,Object> lockSale(Map<String,Object> params);
    Map<String,Object> priorRepair(Map<String,Object> params);
    void insertRepair(Map<String,Object> params);
    int updateDetail(Map<String,Object> params);
    int completeSale(Map<String,Object> params);
    PtCoachFeeRuleEntity currentRule(Map<String,Object> params);
    Map<String,Object> salesTotals(Map<String,Object> params);
    List<Map<String,Object>> monthlyPeers(Map<String,Object> params);
    BigDecimal currentGrade(Map<String,Object> params);
}
