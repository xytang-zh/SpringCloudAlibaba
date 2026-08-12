/**
 * 密码规则校验（单一数据源，前后端语义一致）。
 *
 * 规则：长度 8-20 位，且大小写字母、数字、特殊符号（非字母数字的可见字符）四类中至少包含三种。
 * 与后端 RegisterDTO / PasswordUpdateDTO / UserCreateDTO 的 @Pattern 正则保持同一语义，
 * 修改时前后端必须同步更新。
 */
export const PASSWORD_PATTERN =
  /^(?:(?=.*[a-z])(?=.*[A-Z])(?=.*\d)|(?=.*[a-z])(?=.*[A-Z])(?=.*[^A-Za-z0-9])|(?=.*[a-z])(?=.*\d)(?=.*[^A-Za-z0-9])|(?=.*[A-Z])(?=.*\d)(?=.*[^A-Za-z0-9]))\S{8,20}$/

/** 密码规则提示文案（Naive UI message / rules 共用） */
export const PASSWORD_RULE_MESSAGE = '密码需为 8-20 位，且大小写字母、数字、特殊符号至少包含三种'