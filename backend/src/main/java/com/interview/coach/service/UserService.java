package com.interview.coach.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.interview.coach.dto.LoginRequest;
import com.interview.coach.dto.LoginResponse;
import com.interview.coach.dto.RegisterRequest;
import com.interview.coach.entity.User;

public interface UserService extends IService<User> {
    LoginResponse login(LoginRequest request);
    void register(RegisterRequest request);
    User getUserInfo(Long userId);
}