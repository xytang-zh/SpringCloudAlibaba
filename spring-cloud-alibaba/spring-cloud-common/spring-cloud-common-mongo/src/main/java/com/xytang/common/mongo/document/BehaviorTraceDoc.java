package com.xytang.common.mongo.document;

import lombok.Data;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.mapping.Document;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.Map;

/**
 * 行为埋点文档（sca_log.behavior_trace）。
 *
 * <p>字段对齐 {@code script/sql/mongodb/01-init-collections.js} 的 behavior_trace 契约：
 * 用户、事件类型、页面/资源、扩展属性、IP、时间戳；{@code eventType + createTime} 复合索引支撑行为分析。
 */
@Data
@Document(collection = "behavior_trace")
@CompoundIndexes({
    @CompoundIndex(name = "idx_event_time", def = "{'eventType': 1, 'createTime': -1}")
})
public class BehaviorTraceDoc implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 用户 ID */
    private Long userId;

    /** 事件类型（如 login/logout/page_view/click/search） */
    private String eventType;

    /** 页面 URL（页面浏览类事件） */
    private String pageUrl;

    /** 资源 ID（资源操作类事件，字符串化避免精度丢失） */
    private String resourceId;

    /** 扩展属性（JSON 对象，按事件类型自由扩展） */
    private Map<String, Object> ext;

    /** 来源 IP */
    private String ip;

    /** 创建时间 */
    private LocalDateTime createTime;
}