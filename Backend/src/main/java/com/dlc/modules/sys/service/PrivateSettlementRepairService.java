package com.dlc.modules.sys.service;

import java.util.List;
import java.util.Map;

public interface PrivateSettlementRepairService {
    List<Map<String,Object>> preview(Map<String,Object> scope);
    Map<String,Object> repair(int targetType, Long id, String expectedHash, Long operatorId, Map<String,Object> scope);
}
