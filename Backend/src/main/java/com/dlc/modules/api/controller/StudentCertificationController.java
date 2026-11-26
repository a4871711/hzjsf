package com.dlc.modules.api.controller;

import com.dlc.common.utils.R;
import com.dlc.modules.api.entity.StudentCertification;
import com.dlc.modules.api.service.StudentCertificateStorage;
import com.dlc.modules.api.service.StudentCertificationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Collections;

@RestController
@RequestMapping("/api/studentCertification")
public class StudentCertificationController extends BaseController {
    @Autowired private StudentCertificationService service;
    @Autowired private StudentCertificateStorage storage;

    @RequestMapping("/status")
    public R status(HttpServletRequest request) {
        return R.reOk(service.myStatus(getUserVo(request).getUserId()));
    }

    @RequestMapping(value = "/submit", method = RequestMethod.POST)
    public R submit(StudentCertification form, HttpServletRequest request) {
        service.submit(getUserVo(request).getUserId(), form);
        return R.reOk();
    }

    @RequestMapping(value = "/upload", method = RequestMethod.POST)
    public R upload(@RequestParam("file") MultipartFile file, HttpServletRequest request) throws IOException {
        return R.reOk(Collections.singletonMap("photoKey", storage.upload(getUserVo(request).getUserId(), file)));
    }

    @RequestMapping(value = "/photo", method = RequestMethod.GET)
    public void photo(HttpServletRequest request, HttpServletResponse response) throws IOException {
        Long userId = getUserVo(request).getUserId();
        Object id = service.myStatus(userId).get("id");
        StudentCertification application = service.detail(id == null ? null : Long.valueOf(id.toString()));
        storage.validateOwnedPhoto(userId, application.getPhotoKey());
        storage.write(application.getPhotoKey(), response);
    }
}
