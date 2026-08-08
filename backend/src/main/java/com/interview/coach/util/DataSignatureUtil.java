package com.interview.coach.util;

import com.interview.coach.entity.InterviewRecord;
import com.interview.coach.entity.InterviewSession;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.Map;

@Slf4j
@Component
public class DataSignatureUtil {

    @Value("${data.signature.secret}")
    private String secret;

    private static final String ALGORITHM = "HmacSHA256";
    private static final String SEPARATOR = ":";

    public String sign(String data) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            SecretKeySpec keySpec = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), ALGORITHM);
            mac.init(keySpec);
            byte[] hash = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : hash) {
                sb.append(String.format("%02x", b & 0xff));
            }
            return sb.toString();
        } catch (Exception e) {
            log.error("签名生成失败", e);
            throw new RuntimeException("签名生成失败", e);
        }
    }

    public boolean verify(String data, String signature) {
        if (signature == null || signature.isEmpty()) {
            return false;
        }
        String expected = sign(data);
        // 使用恒定时间比较，防止通过响应时间逐字节推断正确签名（时序攻击）
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                signature.getBytes(StandardCharsets.UTF_8));
    }

    public void signSession(InterviewSession session) {
        String data = buildSessionData(session);
        session.setDataSignature(sign(data));
    }

    public void signRecord(InterviewRecord record) {
        String data = buildRecordData(record);
        record.setDataSignature(sign(data));
    }

    public Map<String, Object> verifySession(InterviewSession session) {
        Map<String, Object> result = new HashMap<>();
        if (session == null) {
            result.put("valid", false);
            result.put("message", "会话不存在");
            return result;
        }
        if (session.getDataSignature() == null) {
            result.put("valid", true);
            result.put("message", "该记录尚未签名（历史数据）");
            return result;
        }
        String data = buildSessionData(session);
        boolean valid = verify(data, session.getDataSignature());
        result.put("valid", valid);
        result.put("message", valid ? "会话数据签名验证通过，数据未被篡改" : "会话数据签名验证失败，数据可能已被篡改");
        result.put("sessionId", session.getId());
        return result;
    }

    public Map<String, Object> verifyRecord(InterviewRecord record) {
        Map<String, Object> result = new HashMap<>();
        if (record == null) {
            result.put("valid", false);
            result.put("message", "记录不存在");
            return result;
        }
        if (record.getDataSignature() == null) {
            result.put("valid", true);
            result.put("message", "该记录尚未签名（历史数据）");
            return result;
        }
        String data = buildRecordData(record);
        boolean valid = verify(data, record.getDataSignature());
        result.put("valid", valid);
        result.put("message", valid ? "面试记录签名验证通过，数据未被篡改" : "面试记录签名验证失败，数据可能已被篡改");
        result.put("recordId", record.getId());
        return result;
    }

    private String buildSessionData(InterviewSession session) {
        return session.getUserId() + SEPARATOR +
                session.getPositionId() + SEPARATOR +
                session.getDifficulty() + SEPARATOR +
                session.getResumeId() + SEPARATOR +
                session.getTotalScore() + SEPARATOR +
                session.getSessionStatus() + SEPARATOR +
                session.getEndTime() + SEPARATOR +
                session.getSummary();
    }

    private String buildRecordData(InterviewRecord record) {
        return record.getSessionId() + SEPARATOR +
                record.getQuestionNumber() + SEPARATOR +
                record.getQuestion() + SEPARATOR +
                record.getUserAnswer() + SEPARATOR +
                record.getScore() + SEPARATOR +
                record.getAiFeedback() + SEPARATOR +
                record.getReferenceAnswer();
    }
}