package com.xytang.system.initializer;

import com.xytang.system.service.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * 超级管理员启动兜底初始化：服务启动完成后调用 {@link UserService#resetSuperAdmin()}，
 * 保证 root 账号凭据（root / Abcd1234）在学习环境中确定可用。
 */
@Component
@Order(1)
@RequiredArgsConstructor
@Slf4j
public class SuperAdminBootstrapInitializer implements ApplicationRunner {

    private final UserService userService;

    @Override
    public void run(ApplicationArguments args) {
        log.info("[SuperAdmin] 开始执行启动兜底：重置超级管理员账号");
        userService.resetSuperAdmin();
        log.info("[SuperAdmin] 启动兜底完成");
    }
}