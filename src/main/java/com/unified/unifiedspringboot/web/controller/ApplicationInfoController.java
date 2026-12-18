package com.unified.unifiedspringboot.web.controller;

import com.unified.unifiedspringboot.web.response.ApplicationInfoResponse;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ApplicationInfoController {

    @GetMapping("/api")
    public ApplicationInfoResponse getApplicationInfoResponse() {
        return new ApplicationInfoResponse("Unified Spring Boot");
    }

}
