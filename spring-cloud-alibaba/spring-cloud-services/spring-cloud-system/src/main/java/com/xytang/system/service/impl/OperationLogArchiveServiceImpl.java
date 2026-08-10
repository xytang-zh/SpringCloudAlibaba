package com.xytang.system.service.impl;

import com.xytang.common.core.response.PageResult;
import com.xytang.common.xxljob.util.JobLogUtil;
import com.xytang.system.service.OperationLogArchiveService;
import com.xytang.system.vo.OperationLogArchiveVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 操作日志冷表查询实现（JdbcTemplate 动态表名查询）。
 *
 * <p>表名由调用方传入的月份（yyyyMM）拼接，月份经正则白名单校验（仅数字），杜绝 SQL 注入；
 * 表不存在时返回空页而不报错（容错月度冷表尚未建成的场景）。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OperationLogArchiveServiceImpl implements OperationLogArchiveService {

    /** 冷表名前缀（{@code system_operation_log_}） */
    private static final String COLD_TABLE_PREFIX = "system_operation_log_";

    /** 月份格式（yyyyMM） */
    private static final DateTimeFormatter MONTH_FORMAT = DateTimeFormatter.ofPattern("yyyyMM");

    /** 月份正则白名单：仅允许 6 位数字 */
    private static final String MONTH_PATTERN = "^\\d{6}$";

    private final JdbcTemplate jdbcTemplate;

    /**
     * 分页查询指定月份冷表；月份缺省用当月，表不存在返回空页。
     *
     * @param month 月份（yyyyMM，可空）
     * @param page  页码（从 1 开始）
     * @param size  每页条数
     * @return 冷表数据分页结果
     */
    @Override
    public PageResult<OperationLogArchiveVO> page(String month, int page, int size) {
        String safeMonth = (month == null || month.isBlank()) ? YearMonth.now().format(MONTH_FORMAT) : month;
        if (!safeMonth.matches(MONTH_PATTERN)) {
            JobLogUtil.warn("[oplog-archive] 非法月份参数 month={}，返回空页", safeMonth);
            return PageResult.empty(page, size);
        }
        String table = COLD_TABLE_PREFIX + safeMonth;
        if (!tableExists(table)) {
            return PageResult.empty(page, size);
        }
        int offset = (page - 1) * size;
        String countSql = "SELECT COUNT(*) FROM " + table;
        String pageSql = "SELECT mongo_id, trace_id, user_id, username, module, action, request_method,"
                + " request_uri, params, result_msg, cost_ms, ip, create_time FROM " + table
                + " ORDER BY create_time DESC LIMIT ? OFFSET ?";
        Long total = jdbcTemplate.queryForObject(countSql, Long.class);
        List<OperationLogArchiveVO> records = jdbcTemplate.query(pageSql,
                (rs, rowNum) -> OperationLogArchiveVO.builder()
                        .mongoId(rs.getString("mongo_id"))
                        .traceId(rs.getString("trace_id"))
                        .userId(toLong(rs.getObject("user_id")))
                        .username(rs.getString("username"))
                        .module(rs.getString("module"))
                        .action(rs.getString("action"))
                        .requestMethod(rs.getString("request_method"))
                        .requestUri(rs.getString("request_uri"))
                        .params(rs.getString("params"))
                        .resultMsg(rs.getString("result_msg"))
                        .costMs(toLong(rs.getObject("cost_ms")))
                        .ip(rs.getString("ip"))
                        .createTime(toLocalDateTime(rs.getObject("create_time")))
                        .build(),
                size, offset);
        return PageResult.of(records, total == null ? 0L : total, page, size);
    }

    /**
     * 检查冷表是否存在（information_schema，容错未建表月份）。
     *
     * @param table 表名
     * @return 是否存在
     */
    private boolean tableExists(String table) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE() AND table_name = ?",
                Integer.class, table);
        return count != null && count > 0;
    }

    /**
     * 安全转换数据库数值为 Long（MySQL BIGINT 可能以 Long 或 BigDecimal 返回）。
     *
     * @param value 数据库值
     * @return Long 值或 null
     */
    private Long toLong(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.longValue();
        }
        return Long.valueOf(value.toString());
    }

    /**
     * 安全转换数据库时间为 LocalDateTime。
     *
     * @param value 数据库值
     * @return LocalDateTime 或 null
     */
    private LocalDateTime toLocalDateTime(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof LocalDateTime localDateTime) {
            return localDateTime;
        }
        return LocalDateTime.parse(value.toString());
    }
}