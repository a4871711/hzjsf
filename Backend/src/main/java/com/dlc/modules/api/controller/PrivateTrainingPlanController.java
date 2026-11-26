package com.dlc.modules.api.controller;

import com.dlc.common.utils.R;
import com.dlc.modules.api.service.PrivateTrainingPlanService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import javax.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/api/privateTrainingPlan")
public class PrivateTrainingPlanController extends BaseController {
    @Autowired private PrivateTrainingPlanService trainingPlanService;

    @PostMapping("/detail")
    public R detail(@RequestParam Long appointmentId, HttpServletRequest request) {
        return R.reOk(trainingPlanService.detail(getUserId(request), appointmentId));
    }

    @PostMapping("/save")
    public R save(@RequestParam Long appointmentId, @RequestParam Integer version,
                  @RequestParam String content, HttpServletRequest request) {
        return R.reOk(trainingPlanService.save(getUserId(request), appointmentId, version, content));
    }
}
