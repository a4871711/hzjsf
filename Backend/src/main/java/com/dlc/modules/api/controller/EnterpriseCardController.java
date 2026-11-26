package com.dlc.modules.api.controller;

import com.dlc.common.utils.R;
import com.dlc.modules.api.service.EnterpriseCardService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import javax.servlet.http.HttpServletRequest;
import java.util.Map;

@RestController
@RequestMapping("/api/enterpriseCard")
public class EnterpriseCardController extends BaseController {
    @Autowired private EnterpriseCardService service;
    @PostMapping("/list") public R list(@RequestParam Map<String,Object> params, HttpServletRequest request) {
        return R.reOk(service.myCards(getUserId(request), params));
    }
    @PostMapping("/detail") public R detail(@RequestParam Long cardId, HttpServletRequest request) {
        return R.reOk(service.detail(getUserId(request), cardId));
    }
    @PostMapping("/preview") public R preview(@RequestParam Long cardId, @RequestParam(required = false) Long recipientId,
            @RequestParam(required = false) String recipientPhone, HttpServletRequest request) {
        Long userId = getUserId(request);
        return R.reOk(recipientPhone == null ? service.preview(userId, cardId, recipientId)
                : service.previewByPhone(userId, cardId, recipientPhone));
    }
    @PostMapping("/transfer") public R transfer(@RequestParam Long cardId, @RequestParam Long recipientId, HttpServletRequest request) {
        return R.reOk(service.transfer(getUserId(request), cardId, recipientId));
    }
}
