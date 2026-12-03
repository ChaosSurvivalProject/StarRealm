package com.chaos.nation.core.menu;

/**
 * 全局菜单参数定义（纯 Java，可单测）。
 *
 * <p>参数用于把"需输入"的命令（如 /f create &lt;名称&gt;）拆成可填写的字段。 客户端渲染输入框，服务端聊天菜单用它生成 {@code suggestCommand} 预填。
 * type 只描述输入校验意图，真正的规则仍由服务端命令再次校验。
 */
public record MenuArg(
    String key, String label, String placeholder, ArgType type, String defaultValue) {

  public enum ArgType {
    /** 任意文本（会做净化：去换行、截断、去前导斜杠）。 */
    TEXT,
    /** 整数（客户端输入框做数字过滤，服务端最终校验）。 */
    INTEGER,
    /** 从固定候选中选择（客户端渲染循环按钮）。 */
    CHOICE
  }

  public MenuArg(String key, String label, String placeholder, ArgType type) {
    this(key, label, placeholder, type, "");
  }

  /** 是否是选择型参数。 */
  public boolean isChoice() {
    return type == ArgType.CHOICE;
  }

  /** 候选项，仅 CHOICE 有效，来自 defaultValue 的竖线分隔。 */
  public String[] choices() {
    if (!isChoice() || defaultValue == null || defaultValue.isBlank()) {
      return new String[0];
    }
    return defaultValue.split("\\|");
  }
}
