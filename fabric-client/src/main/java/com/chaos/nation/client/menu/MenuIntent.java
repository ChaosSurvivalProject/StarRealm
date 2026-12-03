package com.chaos.nation.client.menu;

import com.chaos.nation.core.menu.MenuEntry;
import java.util.List;

/**
 * 菜单点击产生的意图（纯 Java，可单测）。
 *
 * <p>把"点了哪个条目 + 填了什么参数"解析成两种意图之一：发往服务端的命令，或客户端本地动作。
 * 命令带前导斜杠，由适配层直接发包，绕过客户端本地命令树（自定义服务端命令不在客户端树里）。</p>
 */
public record MenuIntent(Kind kind, String value) {

    public enum Kind {
        COMMAND,
        CLIENT_ACTION
    }

    public static MenuIntent command(String command) {
        return new MenuIntent(Kind.COMMAND, command);
    }

    public static MenuIntent action(String actionId) {
        return new MenuIntent(Kind.CLIENT_ACTION, actionId);
    }

    /** 从条目与填写值解析意图；空条目返回 null。 */
    public static MenuIntent resolve(MenuEntry entry, List<String> values) {
        if (entry == null) {
            return null;
        }
        if (entry.isCommand()) {
            String cmd = entry.buildCommand(values == null ? List.of() : values);
            return command(cmd.startsWith("/") ? cmd : "/" + cmd);
        }
        if (entry.isClientAction()) {
            return action(entry.clientAction());
        }
        return null;
    }

    public boolean isCommand() {
        return kind == Kind.COMMAND;
    }

    public boolean isClientAction() {
        return kind == Kind.CLIENT_ACTION;
    }
}
