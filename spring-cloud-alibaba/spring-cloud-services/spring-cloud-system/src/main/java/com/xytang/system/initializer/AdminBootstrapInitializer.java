package com.xytang.system.initializer;

import com.xytang.system.service.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * 管理员启动兜底初始化：服务启动完成后调用 {@link UserService#resetAdmin()}，
 * 保证 admin123 账号凭据（admin123 / Admin123456）在学习环境中确定可用。
 */
@Component
@Order(1)
@RequiredArgsConstructor
@Slf4j
public class AdminBootstrapInitializer implements ApplicationRunner {

    private final UserService userService;

    @Override
    public void run(ApplicationArguments args) {
        log.info("[Admin] 开始执行启动兜底：重置管理员账号");
        userService.resetAdmin();
        log.info("[Admin] 启动兜底完成");
    }
}