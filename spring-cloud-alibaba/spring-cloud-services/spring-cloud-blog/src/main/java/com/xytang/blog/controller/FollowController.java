package com.xytang.blog.controller;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.stp.StpUtil;
import com.xytang.blog.service.FollowService;
import com.xytang.blog.vo.UserVO;
import com.xytang.common.core.response.PageResult;
import com.xytang.common.core.response.R;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 用户关注控制器（/api/blog/users，需登录）：关注/取关、粉丝/关注列表、我的资料。
 */
@Tag(name = "用户关注")
@RestController
@RequestMapping("/users")
@RequiredArgsConstructor
@Validated
public class FollowController {

    private final FollowService followService;

    /**
     * 关注/取消关注目标用户（幂等：已关注则取关，未关注则关注）。
     *
     * <p>需登录。登录用户 ID 从会话中获取，禁止前端传入，防止越权替他人操作。</p>
     *
     * @param id 目标用户 ID
     * @return true=关注成功 false=取消关注成功
     */
    @Operation(summary = "关注/取消关注（需登录，幂等）")
    @PostMapping("/{id}/follow")
    @SaCheckLogin
    public R<Boolean> follow(@PathVariable Long id) {
        return R.ok(followService.toggleFollow(id, StpUtil.getLoginIdAsLong()));
    }

    /**
     * 分页查询粉丝列表（关注了该用户的人）。
     *
     * @param id   目标用户 ID
     * @param page 页码，从 1 开始
     * @param size 每页条数
     * @return 粉丝用户分页结果
     */
    @Operation(summary = "粉丝列表（关注该用户的人）")
    @GetMapping("/{id}/followers")
    @SaCheckLogin
    public R<PageResult<UserVO>> followers(@PathVariable Long id,
                                       @RequestParam(defaultValue = "1") @Min(1) Integer page,
                                       @RequestParam(defaultValue = "10") @Min(1) Integer size) {
        return R.ok(followService.pageFollowers(id, page, size));
    }

    /**
     * 分页查询关注列表（该用户关注的人）。
     *
     * @param id   目标用户 ID
     * @param page 页码，从 1 开始
     * @param size 每页条数
     * @return 关注用户分页结果
     */
    @Operation(summary = "关注列表（该用户关注的人）")
    @GetMapping("/{id}/following")
    @SaCheckLogin
    public R<PageResult<UserVO>> following(@PathVariable Long id,
                                       @RequestParam(defaultValue = "1") @Min(1) Integer page,
                                       @RequestParam(defaultValue = "10") @Min(1) Integer size) {
        return R.ok(followService.pageFollowing(id, page, size));
    }

    /**
     * 查询当前登录用户的完整资料（含 bio、关注数、粉丝数）。
     *
     * @return 当前登录用户资料 VO
     */
    @Operation(summary = "我的完整资料（需登录，含 bio/关注数/粉丝数）")
    @GetMapping("/me/mine")
    @SaCheckLogin
    public R<UserVO> mine() {
        return R.ok(followService.getProfile(StpUtil.getLoginIdAsLong()));
    }
}