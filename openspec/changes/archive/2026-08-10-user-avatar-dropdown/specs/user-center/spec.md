## MODIFIED Requirements

### Requirement: 个人主页

系统 SHALL 提供个人主页展示当前登录用户的基本信息（头像、昵称、简介、关注数、粉丝数、获赞数、文章数）与最近发布的文章列表；获赞数 SHALL 统计该用户所有已发布（未删除）文章被点赞的总数。

#### Scenario: 查看个人主页

- **WHEN** 登录用户进入个人主页
- **THEN** 展示用户基本信息与统计数字（含获赞数），以及其最近发布的文章列表

## ADDED Requirements

### Requirement: 我的资料统计

系统 SHALL 在获取当前登录用户完整资料（`GET /api/blog/users/me/mine`）时返回粉丝数 `followerCount`、关注数 `followCount` 与获赞数 `likeCount` 三个统计字段，供个人主页与顶栏头像下拉卡片复用。

#### Scenario: 获取我的资料含获赞数

- **WHEN** 前端调用获取当前登录用户完整资料接口
- **THEN** 返回的 `UserVO` 包含 `followerCount`、`followCount`、`likeCount` 三个统计字段，`likeCount` 为该用户所有文章被点赞总数