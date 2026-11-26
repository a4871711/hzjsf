package com.dlc.modules.api.service;

import com.dlc.modules.api.entity.EnterpriseCardOrder;
import com.dlc.modules.api.entity.EnterpriseCardOrderEdit;
import java.util.Map;

public interface EnterpriseCardService {
    Map<String,Object> options(String storeScope);
    Map<String,Object> lookupMember(Long memberId);
    Map<String,Object> lookupMemberByPhone(String phone);
    Map<String,Object> create(EnterpriseCardOrder form, Long operatorId, String storeScope);
    Map<String,Object> orders(Map<String,Object> params, String storeScope);
    Map<String,Object> orderDetail(Long orderId, String storeScope);
    void updateOrder(EnterpriseCardOrderEdit form, String storeScope);
    Map<String,Object> myCards(Long userId, Map<String,Object> params);
    Map<String,Object> detail(Long userId, Long cardId);
    Map<String,Object> preview(Long userId, Long cardId, Long recipientId);
    Map<String,Object> previewByPhone(Long userId, Long cardId, String recipientPhone);
    Map<String,Object> transfer(Long userId, Long cardId, Long recipientId);
}
