package com.xytang.auth.service.impl;

import cn.hutool.captcha.CaptchaUtil;
import cn.hutool.captcha.LineCaptcha;
import cn.hutool.core.codec.Base64;
import cn.hutool.core.util.IdUtil;
import com.xytang.auth.constant.AuthConstants;
import com.xytang.auth.service.CaptchaService;
import com.xytang.auth.vo.CaptchaVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Duration;

/**
 * 文字图形验证码服务：生成图片验证码，答案存 Redis（TTL 5 分钟），校验忽略大小写且一次性消费。
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CaptchaServiceImpl implements CaptchaService {

    private static final int CAPTCHA_WIDTH = 120;
    private static final int CAPTCHA_HEIGHT = 40;
    private static final int CAPTCHA_CODE_COUNT = 4;
    private static final int CAPTCHA_LINE_COUNT = 20;
    private static final Duration CAPTCHA_TTL = Duration.ofMinutes(AuthConstants.CAPTCHA_TTL_MINUTES);

    private final StringRedisTemplate stringRedisTemplate;

    /**
     * 生成文字图形验证码：随机 4 位字符画线干扰，答案以 captchaKey 为 Key 存 Redis（TTL 5 分钟）。
     *
     * @return 验证码 VO（captchaKey + 图片 Base64）
     */
    @Override
    public CaptchaVO generate() {
        LineCaptcha captcha = CaptchaUtil.createLineCaptcha(
                CAPTCHA_WIDTH, CAPTCHA_HEIGHT, CAPTCHA_CODE_COUNT, CAPTCHA_LINE_COUNT);
        String captchaKey = IdUtil.fastSimpleUUID();
        stringRedisTemplate.opsForValue().set(
                AuthConstants.CAPTCHA_IMAGE_PREFIX + captchaKey, captcha.getCode(), CAPTCHA_TTL);
        return CaptchaVO.builder()
                .captchaKey(captchaKey)
                .imageBase64("data:image/png;base64," + Base64.encode(captcha.getImageBytes()))
                .build();
    }

    /**
     * 校验验证码：忽略大小写比较，无论结果均立即删除（一次性消费，防暴力重试复用）。
     *
     * @param captchaKey 生成时返回的 Key
     * @param code       用户输入的验证码
     * @return true=校验通过
     */
    @Override
    public boolean verify(String captchaKey, String code) {
        if (!StringUtils.hasText(captchaKey) || !StringUtils.hasText(code)) {
            return false;
        }
        String redisKey = AuthConstants.CAPTCHA_IMAGE_PREFIX + captchaKey;
        String savedCode = stringRedisTemplate.opsForValue().get(redisKey);
        if (savedCode == null) {
            return false;
        }
        // 一次性消费：无论答案是否匹配都删除，防止对同一验证码暴力重试
        stringRedisTemplate.delete(redisKey);
        return savedCode.equalsIgnoreCase(code.trim());
    }
}
