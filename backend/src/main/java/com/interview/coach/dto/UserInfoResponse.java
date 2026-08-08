package com.interview.coach.dto;

import lombok.Data;

@Data
public class UserInfoResponse {
    private Long id;
    private String username;
    private String nickname;
    private String role;
    private String email;
    private String phone;
    private String avatar;

    public UserInfoResponse() {}

    public UserInfoResponse(Long id, String username, String nickname, String role, String email, String phone, String avatar) {
        this.id = id;
        this.username = username;
        this.nickname = nickname;
        this.role = role;
        this.email = email;
        this.phone = phone;
        this.avatar = avatar;
    }
}
