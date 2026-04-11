package com.yzh.aizhikuresourcebackend.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * @author 杨振华
 * @since 2026/4/11
 **/
@RestController
@RequestMapping("/user")
public class UserController {
    @GetMapping("/test")
    public String test(){
        return "ok";
    }
}
