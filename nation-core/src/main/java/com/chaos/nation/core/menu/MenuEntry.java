package com.chaos.nation.core.menu;

import java.util.List;

/**
 * 全局菜单条目（纯 Java，可单测）。
 *
 * <p>一个条目要么对应一条服务端命令（{@link #command} 非空），要么对应一个客户端本地动作 （{@link #clientAction}
 * 非空），二者互斥。命令不带前导斜杠，由适配层按通道补 "/"。 args 按声明顺序追加到命令末尾，形成最终命令串。
 */
public record MenuEntry(
    String id,
    String label,
    String description,
    String command,
    List<MenuArg> args,
    String clientAction,
    boolean adminOnly) {

  /** 服务端命令条目。 */
  public static MenuEntry cmd(
      String id, String label, String description, String command, MenuArg... args) {
    return new MenuEntry(id, label, description, command, List.of(args), null, false);
  }

  /** 管理员命令条目（仅 OP / starrealm.admin 可用）。 */
  public static MenuEntry admin(
      String id, String label, String description, String command, MenuArg... args) {
    return new MenuEntry(id, label, description, command, List.of(args), null, true);
  }

  /** 客户端本地动作条目，例如打开设置、切换 HUD。 */
  public static MenuEntry client(String id, String label, String description, String action) {
    return new MenuEntry(id, label, description, null, List.of(), action, false);
  }

  public boolean isCommand() {
    return command != null && !command.isBlank();
  }

  public boolean isClientAction() {
    return clientAction != null && !clientAction.isBlank();
  }

  public boolean needsInput() {
    return !args.isEmpty();
  }

  /**
   * 用给定参数值拼出最终命令串（不含前导斜杠）。
   *
   * <p>缺失或空白的参数用占位符 &lt;key&gt; 代替，主要用于服务端 suggestCommand 预填。 所有参数值先经 {@link #sanitize}
   * 净化，杜绝换行/前导斜杠注入。
   */
  public String buildCommand(List<String> values) {
    if (!isCommand()) {
      return "";
    }
    StringBuilder sb = new StringBuilder(command);
    for (int i = 0; i < args.size(); i++) {
      MenuArg arg = args.get(i);
      String raw = i < values.size() ? values.get(i) : null;
      String value = raw == null || raw.isBlank() ? "<" + arg.key() + ">" : sanitize(raw);
      sb.append(' ').append(value);
    }
    return sb.toString();
  }

  /** 生成带占位符的命令模板，供聊天菜单 suggestCommand 预填。 */
  public String commandTemplate() {
    return buildCommand(List.of());
  }

  /** 参数净化：去首尾空白、去换行、去前导斜杠、限长。 */
  public static String sanitize(String raw) {
    if (raw == null) {
      return "";
    }
    String v = raw.trim().replace("\r", "").replace("\n", " ").replace("\t", " ");
    while (v.startsWith("/")) {
      v = v.substring(1).trim();
    }
    if (v.length() > 256) {
      v = v.substring(0, 256);
    }
    return v;
  }
}
