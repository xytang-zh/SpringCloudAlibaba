package com.xytang.common.web.handler;

import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.exception.NotRoleException;
import com.xytang.common.core.exception.BusinessException;
import com.xytang.common.core.response.BizCode;
import com.xytang.common.core.response.R;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.rpc.RpcException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.stream.Collectors;

/**
 * 全局异常处理器（单一业务码体系）。
 *
 * <p>异常 → 业务码 → HTTP 状态码映射；message 始终为用户友好文案，
 * 开发详情仅通过日志输出，不写入响应体。
 *
 * <p>catch 顺序严格遵循「先小后大」：400 组参数相关 → 401/403 权限 → 404/405 路径方法 → 409 冲突 → 500 RPC。
 * 禁止 {@code catch(Exception|Throwable)}（后端红线 3），未覆盖的代码级 Bug 直接由 Tomcat 默认 500 页暴露便于修复。
 */
@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    /**
     * 业务异常处理：按其自带的错误码与 HTTP 状态码返回，message 不暴露内部细节。
     *
     * @param e   业务异常（含 code/message/httpStatus）
     * @param req 当前请求（用于日志定位）
     * @return 统一失败响应
     */
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<R<Void>> handleBusiness(BusinessException e, HttpServletRequest req) {
        log.warn("[BizException] {} {} -> code={} msg={}",
                req.getMethod(), req.getRequestURI(), e.getCode(), e.getMessage());
        return ResponseEntity.status(HttpStatus.valueOf(e.getHttpStatus()))
            .body(R.fail(e.getErrorCode(), e.getMessage()));
    }

    /**
     * 请求体参数校验失败（{@code @Valid @RequestBody} DTO），拼接字段错误明细后返回 400。
     *
     * @param e   处理方法参数校验异常
     * @param req 当前请求（用于日志定位）
     * @return 400 参数错误响应
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<R<Void>> handleValidation(MethodArgumentNotValidException e, HttpServletRequest req) {
        String detail = e.getBindingResult().getFieldErrors().stream()
                .map(fe -> fe.getField() + ": " + fe.getDefaultMessage())
                .collect(Collectors.joining("; "));
        String message = BizCode.PARAM_ERROR.getUserMessage() + "：" + detail;
        log.warn("[ParamInvalid] {} {} -> {}", req.getMethod(), req.getRequestURI(), detail);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
            .body(R.fail(BizCode.PARAM_ERROR, message));
    }

    /**
     * 表单绑定校验失败（非 {@code @RequestBody} 场景），处理逻辑同参数校验。
     *
     * @param e   表单绑定异常
     * @param req 当前请求（用于日志定位）
     * @return 400 参数错误响应
     */
    @ExceptionHandler(BindException.class)
    public ResponseEntity<R<Void>> handleBind(BindException e, HttpServletRequest req) {
        String detail = e.getBindingResult().getFieldErrors().stream()
                .map(fe -> fe.getField() + ": " + fe.getDefaultMessage())
                .collect(Collectors.joining("; "));
        String message = BizCode.PARAM_ERROR.getUserMessage() + "：" + detail;
        log.warn("[BindInvalid] {} {} -> {}", req.getMethod(), req.getRequestURI(), detail);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
            .body(R.fail(BizCode.PARAM_ERROR, message));
    }

    /**
     * 请求体 JSON 解析失败（空 body / 格式错误 / 字段类型不匹配），统一归 400。
     *
     * @param e   消息不可读异常
     * @param req 当前请求（用于日志定位）
     * @return 400 参数错误响应
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<R<Void>> handleMessageNotReadable(HttpMessageNotReadableException e,
                                                              HttpServletRequest req) {
        String cause = e.getMostSpecificCause() != null ? e.getMostSpecificCause().getMessage() : e.getMessage();
        log.warn("[RequestBodyParse] {} {} -> cause={}", req.getMethod(), req.getRequestURI(), cause);
        String message = BizCode.PARAM_ERROR.getUserMessage() + "：请求体格式错误";
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
            .body(R.fail(BizCode.PARAM_ERROR, message));
    }

    /**
     * 缺少必要请求参数（{@code @RequestParam} 未传）。
     *
     * @param e   缺少参数异常
     * @param req 当前请求（用于日志定位）
     * @return 400 缺少参数响应
     */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<R<Void>> handleMissingParam(MissingServletRequestParameterException e,
                                                       HttpServletRequest req) {
        String message = BizCode.PARAM_MISSING.getUserMessage() + "：" + e.getParameterName();
        log.warn("[ParamMissing] {} {} -> {}", req.getMethod(), req.getRequestURI(), e.getParameterName());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
            .body(R.fail(BizCode.PARAM_MISSING, message));
    }

    /**
     * 参数类型不匹配（如把字符串传给 Long 入参）。
     *
     * @param e   类型不匹配异常
     * @param req 当前请求（用于日志定位）
     * @return 400 参数类型错误响应
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<R<Void>> handleTypeMismatch(MethodArgumentTypeMismatchException e,
                                                      HttpServletRequest req) {
        String message = BizCode.PARAM_TYPE_ERROR.getUserMessage() + "：" + e.getName();
        log.warn("[ParamTypeMismatch] {} {} -> {}", req.getMethod(), req.getRequestURI(), e.getName());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
            .body(R.fail(BizCode.PARAM_TYPE_ERROR, message));
    }

    /**
     * Sa-Token 未登录异常：统一返回 401 与"未登录"文案，前端据此跳转登录页。
     *
     * @param e   未登录异常
     * @param req 当前请求（用于日志定位）
     * @return 401 未登录响应
     */
    @ExceptionHandler(NotLoginException.class)
    public ResponseEntity<R<Void>> handleNotLogin(NotLoginException e, HttpServletRequest req) {
        log.warn("[NotLogin] {} {} -> type={}", req.getMethod(), req.getRequestURI(), e.getType());
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
            .body(R.fail(BizCode.AUTH_TOKEN_MISSING));
    }

    /**
     * Sa-Token 角色/权限校验失败（{@code @SaCheckRole / @SaCheckPermission}）：统一返回 403 与"无权限操作"。
     *
     * @param e   角色/权限异常（NotRoleException / NotPermissionException）
     * @param req 当前请求（用于日志定位）
     * @return 403 无权限响应
     */
    @ExceptionHandler({NotRoleException.class, NotPermissionException.class})
    public ResponseEntity<R<Void>> handleNoPermission(RuntimeException e, HttpServletRequest req) {
        log.warn("[NoPermission] {} {} -> {}", req.getMethod(), req.getRequestURI(), e.getMessage());
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
            .body(R.fail(BizCode.AUTH_PERMISSION_DENIED));
    }

    /**
     * 请求方法不支持（如用 GET 调 POST 接口），返回 405 并提示允许的方法。
     *
     * @param e   方法不支持异常
     * @param req 当前请求（用于日志定位）
     * @return 405 方法不允许响应
     */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<R<Void>> handleMethodNotSupported(HttpRequestMethodNotSupportedException e,
                                                             HttpServletRequest req) {
        log.warn("[405 MethodNotAllowed] {} {} -> method={}", req.getMethod(), req.getRequestURI(),
                e.getMethod());
        String message = BizCode.METHOD_NOT_ALLOWED.getUserMessage() + "：" + e.getMethod();
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
            .body(R.fail(BizCode.METHOD_NOT_ALLOWED, message));
    }

    /**
     * 静态资源/接口路径不存在（Spring MVC 6.x+ 抛此异常替代直接 404）。
     *
     * @param e   资源不存在异常
     * @param req 当前请求（用于日志定位）
     * @return 404 资源不存在响应
     */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<R<Void>> handleNoResource(NoResourceFoundException e, HttpServletRequest req) {
        log.warn("[404 NoResource] {} {} -> path={}", req.getMethod(), req.getRequestURI(),
                e.getResourcePath());
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
            .body(R.fail(BizCode.CONTENT_NOT_FOUND));
    }

    /**
     * 数据库唯一约束冲突（用户名/手机号/邮箱重复、关注重复等），返回 409 资源已存在。
     *
     * <p>Service 层已自行 catch 细化场景者优先；此处作为兜底统一 409。
     *
     * @param e   重复键异常
     * @param req 当前请求（用于日志定位）
     * @return 409 资源冲突响应
     */
    @ExceptionHandler(DuplicateKeyException.class)
    public ResponseEntity<R<Void>> handleDuplicateKey(DuplicateKeyException e, HttpServletRequest req) {
        String cause = e.getMostSpecificCause() != null ? e.getMostSpecificCause().getMessage() : e.getMessage();
        log.warn("[DB:DuplicateKey] {} {} -> cause={}", req.getMethod(), req.getRequestURI(), cause);
        return ResponseEntity.status(HttpStatus.CONFLICT)
            .body(R.fail(BizCode.AUTH_USER_EXISTED));
    }

    /**
     * Dubbo RPC 调用失败（超时/断连/反序列化/下游不可用），统一返回 500 降级。
     *
     * @param e   Dubbo RPC 异常
     * @param req 当前请求（用于日志定位）
     * @return 500 系统繁忙响应
     */
    @ExceptionHandler(RpcException.class)
    public ResponseEntity<R<Void>> handleRpc(RpcException e, HttpServletRequest req) {
        log.error("[DubboRpc] {} {} -> code={} msg={}", req.getMethod(), req.getRequestURI(),
                e.getCode(), e.getMessage(), e);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
            .body(R.fail(BizCode.RPC_ERROR));
    }
}
