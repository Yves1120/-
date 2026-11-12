package com.interview.coach.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.apache.ibatis.executor.Executor;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.plugin.Interceptor;
import org.apache.ibatis.plugin.Intercepts;
import org.apache.ibatis.plugin.Invocation;
import org.apache.ibatis.plugin.Plugin;
import org.apache.ibatis.plugin.Signature;
import org.apache.ibatis.session.ResultHandler;
import org.apache.ibatis.session.RowBounds;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Properties;
import java.util.regex.Pattern;

/**
 * SQL 执行日志拦截器：记录每条 SQL 的语句、参数、耗时与影响行数。
 * <p>解决生产环境排查问题需要的两类信息：
 * 1. 数据库操作语句 + 参数（参数超长截断，敏感字段由入参方保证，这里不做二次脱敏）
 * 2. 执行耗时：超过 {@link #SLOW_SQL_MS} 的慢 SQL 单独打 WARN 告警
 * <p>输出走 SLF4J（logger = 类名），由 logback-spring.xml 统一落文件 app.log。
 * <p>设计说明：
 * - 只在 Executor 层拦截（4 参 query 与 update），6 参 query 是 CachingExecutor 内部委托调用，
 *   只放行不记录，避免同一条 SQL 打两次日志；
 * - 日志失败绝不能影响业务执行，所有取值放在 finally 且对异常吞掉。
 */
@Slf4j
@Component
@Intercepts({
        @Signature(type = Executor.class, method = "query",
                args = {MappedStatement.class, Object.class, RowBounds.class, ResultHandler.class}),
        @Signature(type = Executor.class, method = "query",
                args = {MappedStatement.class, Object.class, RowBounds.class, ResultHandler.class,
                        org.apache.ibatis.cache.CacheKey.class, BoundSql.class}),
        @Signature(type = Executor.class, method = "update",
                args = {MappedStatement.class, Object.class})
})
public class SqlLogInterceptor implements Interceptor {

    /** 慢 SQL 阈值（毫秒），超过打 WARN */
    private static final long SLOW_SQL_MS = 1000;
    /** SQL 文本最大记录长度 */
    private static final int MAX_SQL_LENGTH = 500;
    /** 参数最大记录长度 */
    private static final int MAX_PARAM_LENGTH = 200;
    /** 压缩 SQL 里的换行与多余空白，方便日志检索 */
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    @Autowired
    private ObjectMapper objectMapper;

    @Override
    public Object intercept(Invocation invocation) throws Throwable {
        long start = System.currentTimeMillis();
        Object result = null;
        Throwable error = null;
        try {
            result = invocation.proceed();
            return result;
        } catch (Throwable t) {
            error = t;
            throw t;
        } finally {
            long elapsed = System.currentTimeMillis() - start;
            try {
                logSql(invocation, elapsed, error, result);
            } catch (Exception e) {
                // 日志环节的任何异常都不能影响业务主流程
                log.debug("[SQL日志] 记录SQL日志失败: {}", e.getMessage());
            }
        }
    }

    private void logSql(Invocation invocation, long elapsed, Throwable error, Object result) {
        MappedStatement ms = (MappedStatement) invocation.getArgs()[0];
        Object param = invocation.getArgs().length > 1 ? invocation.getArgs()[1] : null;

        // 注意：新版 MyBatis 的 DefaultSqlSession 直接调用 6 参 query（带 CacheKey/BoundSql），
        // 不能按参数个数区分"内外层调用"来去重——内层自调用不经过代理，天然不会重复记录
        String sql;
        int resultCount = -1;
        try {
            // 6 参调用直接携带 BoundSql，无需再经 MappedStatement 计算
            BoundSql boundSql = invocation.getArgs().length == 6
                    ? (BoundSql) invocation.getArgs()[5]
                    : ms.getBoundSql(param);
            sql = WHITESPACE.matcher(boundSql.getSql()).replaceAll(" ").trim();
        } catch (Exception e) {
            sql = "(获取SQL失败: " + e.getMessage() + ")";
        }
        if (sql.length() > MAX_SQL_LENGTH) {
            sql = sql.substring(0, MAX_SQL_LENGTH) + "...(截断)";
        }
        String sqlId = ms.getId();

        // 统计影响行数/返回行数
        if (error == null) {
            if (result instanceof Integer) {
                resultCount = (Integer) result;
            } else if (result instanceof List) {
                resultCount = ((List<?>) result).size();
            }
        }

        String params = stringifyParams(param);
        if (error != null) {
            log.error("[SQL执行] id={} 耗时{}ms 结果:异常({}: {}) sql={} 参数={}",
                    sqlId, elapsed, error.getClass().getSimpleName(), error.getMessage(), sql, params);
        } else if (elapsed > SLOW_SQL_MS) {
            log.warn("[慢SQL] id={} 耗时{}ms 行数:{} sql={} 参数={}", sqlId, elapsed, resultCount, sql, params);
        } else {
            log.info("[SQL执行] id={} 耗时{}ms 行数:{} sql={} 参数={}", sqlId, elapsed, resultCount, sql, params);
        }
    }

    /** 参数序列化：脱敏敏感字段、超长截断，序列化失败降级为类型名提示 */
    private String stringifyParams(Object param) {
        if (param == null) {
            return "无";
        }
        try {
            String json = objectMapper.writeValueAsString(param);
            json = Pattern.compile("(\"(password|passwd|token|secret|apiKey|api_key)\"\\s*:\\s*\")([^\"]*)(\")",
                            Pattern.CASE_INSENSITIVE)
                    .matcher(json).replaceAll("$1***$4");
            if (json.length() > MAX_PARAM_LENGTH) {
                json = json.substring(0, MAX_PARAM_LENGTH) + "...(截断)";
            }
            return json;
        } catch (Exception e) {
            return "(" + param.getClass().getSimpleName() + ")";
        }
    }

    @Override
    public Object plugin(Object target) {
        // 只包装 Executor，避免对其他类型对象误代理
        return target instanceof Executor ? Plugin.wrap(target, this) : target;
    }

    @Override
    public void setProperties(Properties properties) {
        // 无外部配置项
    }
}
