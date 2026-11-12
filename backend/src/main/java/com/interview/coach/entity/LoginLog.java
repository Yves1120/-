package com.interview.coach.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 登录日志：记录每次登录的成功/失败，用于安全审计
 */
@Data
@TableName("login_log")
public class LoginLog {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /** 用户ID（用户名不存在时为 null） */
    private Long userId;

    /** 尝试登录的用户名 */
    private String username;

    /** 客户端 IP */
    private String ip;

    /** User-Agent */
    private String userAgent;

    /** 结果：SUCCESS / FAILURE */
    private String result;

    /** 说明（失败原因等） */
    private String message;

    private LocalDateTime createTime;
}
