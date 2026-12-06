package com.chaos.nation.core.menu;

import static com.chaos.nation.core.menu.MenuArg.ArgType.CHOICE;
import static com.chaos.nation.core.menu.MenuArg.ArgType.INTEGER;
import static com.chaos.nation.core.menu.MenuArg.ArgType.TEXT;
import static com.chaos.nation.core.menu.MenuEntry.admin;
import static com.chaos.nation.core.menu.MenuEntry.client;
import static com.chaos.nation.core.menu.MenuEntry.cmd;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * StarRealm 全局菜单目录：所有可点击操作的唯一事实源（纯 Java，双端共用）。
 *
 * <p>服务端 /menu 聊天菜单与 Fabric 客户端 N 键 GUI 都从本目录渲染，保证三端功能一致、 无需记忆指令。命令串不带前导斜杠，实际发送时由适配层补
 * "/"。玩家条目与管理员条目 分开标记，未授权玩家在双端都看不到管理员操作。
 */
public final class MenuCatalog {

  private static final List<MenuCategory> CATEGORIES = build();

  /** 全部分组，顺序即菜单展示顺序。 */
  public static List<MenuCategory> categories() {
    return CATEGORIES;
  }

  /** 按 id 精确查找条目；不存在返回 null。 */
  public static MenuEntry find(String id) {
    if (id == null) {
      return null;
    }
    for (MenuCategory category : CATEGORIES) {
      for (MenuEntry entry : category.entries()) {
        if (entry.id().equals(id)) {
          return entry;
        }
      }
    }
    return null;
  }

  /** 对指定权限可见的分组（剔除空分组）。 */
  public static List<MenuCategory> visibleTo(boolean admin) {
    List<MenuCategory> out = new ArrayList<>();
    for (MenuCategory category : CATEGORIES) {
      List<MenuEntry> entries = category.visibleTo(admin);
      if (!entries.isEmpty()) {
        out.add(new MenuCategory(category.id(), category.title(), category.description(), entries));
      }
    }
    return out;
  }

  /** 条目总数（含管理员条目），用于一致性校验。 */
  public static int totalEntries() {
    int n = 0;
    for (MenuCategory category : CATEGORIES) {
      n += category.entries().size();
    }
    return n;
  }

  private static MenuArg arg(String key, String label, String placeholder, MenuArg.ArgType type) {
    return new MenuArg(key, label, placeholder, type);
  }

  private static MenuArg choice(String key, String label, String options) {
    return new MenuArg(key, label, options, CHOICE, options);
  }

  private static List<MenuCategory> build() {
    Map<String, List<MenuEntry>> grouped = new LinkedHashMap<>();

    grouped.put(
        "faction",
        List.of(
            cmd(
                "f.create",
                "创建阵营",
                "创建一个新阵营，你是初始所有者",
                "f create",
                arg("name", "阵营名称", "例如：星穹远征军", TEXT)),
            cmd("f.join", "加入阵营", "加入公开阵营，或凭邀请 ID 加入", "f join", arg("name", "阵营名称", "阵营名", TEXT)),
            cmd("f.list", "阵营列表", "查看全部阵营", "f list"),
            cmd("f.info", "我的阵营", "查看自己阵营的详细信息", "f info"),
            cmd("f.members", "成员列表", "查看阵营成员与职位", "f members"),
            cmd("f.invites", "我的邀请", "查看收到的阵营邀请", "f invites"),
            cmd("f.invite", "邀请玩家", "邀请一名玩家加入阵营", "f invite", arg("player", "玩家名", "玩家 ID", TEXT)),
            cmd("f.home", "返回阵营家", "传送到阵营设定的家", "f home"),
            cmd("f.sethome", "设置阵营家", "把当前位置设为阵营家", "f sethome"),
            cmd("f.claim", "占领区块", "占领脚下的区块", "f claim"),
            cmd("f.unclaim", "放弃区块", "放弃脚下区块的占领", "f unclaim"),
            cmd("f.power", "阵营能量", "查看阵营能量状态", "f power"),
            cmd(
                "f.joinmode",
                "加入方式",
                "切换公开/邀请加入",
                "f joinmode",
                choice("mode", "方式", "open|invite")),
            cmd("f.leave", "退出阵营", "离开当前阵营", "f leave"),
            cmd(
                "treaty.propose",
                "发起条约",
                "向另一阵营发起条约提案",
                "treaty propose",
                arg("id", "对方阵营ID", "整数", INTEGER),
                arg("terms", "条款标签", "例如：互不侵犯", TEXT)),
            cmd(
                "treaty.confirm",
                "确认条约",
                "确认待生效的条约",
                "treaty confirm",
                arg("id", "条约号", "整数", INTEGER)),
            cmd(
                "treaty.view",
                "查看条约",
                "查看条约状态与有效期",
                "treaty view",
                arg("id", "条约号", "整数", INTEGER))));

    grouped.put(
        "nation",
        List.of(
            cmd(
                "nation.create",
                "注册国家",
                "校验名称并注册国家",
                "nation create",
                arg("name", "国家名称", "例如：星穹联邦", TEXT)),
            cmd(
                "nation.claim",
                "占领为国家",
                "把脚下区块划归某国家",
                "nation claim",
                arg("id", "国家 ID", "整数", INTEGER)),
            cmd("nation.release", "放弃区块主张", "放弃脚下区块的国家主张", "nation release"),
            cmd("nation.info", "国家/区块信息", "查询当前区块归属", "nation info")));

    grouped.put(
        "economy",
        List.of(
            cmd("econ.balance", "阵营金库", "查看阵营金库余额", "econ balance"),
            cmd("econ.dividend", "领取分红", "领取阵营金库分红", "econ dividend"),
            cmd("econ.site", "当前资源点", "查看脚下区块的资源点", "econ site"),
            cmd("econ.sites", "阵营资源点", "列出阵营全部资源点", "econ sites"),
            cmd(
                "auction.sell",
                "拍卖挂卖",
                "挂单出售物品",
                "auction sell",
                arg("item", "物品 ID", "例如：diamond", TEXT),
                arg("price", "单价", "整数", INTEGER),
                arg("amount", "数量", "整数", INTEGER)),
            cmd(
                "auction.buy",
                "拍卖挂买",
                "挂单收购物品",
                "auction buy",
                arg("item", "物品 ID", "例如：diamond", TEXT),
                arg("price", "单价", "整数", INTEGER),
                arg("amount", "数量", "整数", INTEGER)),
            cmd(
                "auction.book",
                "订单簿/指导价",
                "查看某物品订单簿与动态指导价",
                "auction book",
                arg("item", "物品 ID", "例如：diamond", TEXT)),
            cmd("auction.orders", "我的挂单", "查看我当前的挂单", "auction orders")));

    grouped.put(
        "quest",
        List.of(
            cmd("quest.list", "任务列表", "查看可接取的任务与进度", "quest list"),
            cmd("quest.contribution", "本周贡献", "查看本周阵营贡献", "quest contribution"),
            cmd(
                "quest.claim",
                "领取任务奖励",
                "按任务 ID 领取奖励",
                "quest claim",
                arg("id", "任务 ID", "整数", INTEGER)),
            cmd("reputation.view", "势力声望", "查看对各 NPC 势力的声望", "reputation view")));

    grouped.put(
        "siege",
        List.of(
            cmd("siege.status", "据点战况", "查看当前区块的战况", "siege status"),
            cmd(
                "siege.declare",
                "对据点宣战",
                "对当前区块的守方阵营宣战",
                "siege declare",
                arg("id", "守方阵营 ID", "整数", INTEGER))));

    grouped.put(
        "season",
        List.of(
            cmd("season.info", "赛季信息", "查看当前赛季与我的称号", "season info"),
            cmd("season.board", "荣耀榜", "查看赛季荣耀榜 TOP10", "season board"),
            cmd("season.theme", "赛季主题", "查看本季规则主题与倍率", "season theme")));

    grouped.put(
        "expedition",
        List.of(
            cmd("expedition.status", "远征战场", "查看进行中的远征战场", "expedition status"),
            cmd(
                "expedition.signup",
                "报名远征",
                "报名前往目标服务器",
                "expedition signup",
                arg("server", "目标服名", "例如：beta-1", TEXT))));

    grouped.put(
        "chat",
        List.of(
            cmd(
                "chat.channel",
                "切换频道",
                "切换默认聊天频道",
                "chat channel",
                choice("channel", "频道", "global|local")),
            cmd(
                "chat.reply",
                "回复私聊",
                "回复上一条私聊",
                "chat reply",
                arg("message", "回复内容", "输入消息", TEXT)),
            cmd(
                "chat.msg",
                "发送私聊",
                "给指定玩家发私聊",
                "chat msg",
                arg("player", "玩家名", "玩家 ID", TEXT),
                arg("message", "消息内容", "输入消息", TEXT)),
            cmd("chat.ignorelist", "屏蔽列表", "查看已屏蔽的玩家", "chat ignorelist"),
            cmd(
                "chat.ignore",
                "屏蔽玩家",
                "屏蔽指定玩家",
                "chat ignore",
                arg("player", "玩家名", "玩家 ID", TEXT)),
            cmd(
                "chat.unignore",
                "取消屏蔽",
                "取消屏蔽指定玩家",
                "chat unignore",
                arg("player", "玩家名", "玩家 ID", TEXT))));

    grouped.put(
        "progress",
        List.of(
            cmd("skill.panel", "技能面板", "查看全部技能等级", "skill panel"),
            cmd(
                "skill.top",
                "技能排行",
                "查看某技能的排行榜",
                "skill top",
                arg("skill", "技能名", "例如：mining", TEXT)),
            cmd("ach.panel", "成就等级", "查看成就等级与进度", "ach panel"),
            cmd("ach.list", "成就列表", "查看成就（可选分类）", "ach list"),
            cmd("ach.top", "成就排行", "查看成就点排行榜", "ach top"),
            cmd("profession.view", "职业专精", "查看四条专精路线与当前加成", "profession view"),
            cmd(
                "profession.select",
                "选择专精",
                "选择/切换专精路线（7天冷却）",
                "profession select",
                choice("route", "路线", "warrior|artisan|gatherer|explorer"))));

    grouped.put(
        "death",
        List.of(
            cmd("death.checkin", "每日签到", "领取每日签到奖励", "death checkin"),
            cmd("death.chances", "签到概率", "查看签到彩蛋概率", "death checkin chance"),
            cmd("death.stats", "死亡统计", "查看个人死亡统计", "death stats"),
            cmd("death.top", "死亡排行", "查看死亡排行", "death top"),
            cmd("death.recipe", "卷轴配方", "查看重生卷轴配方", "death recipe"),
            cmd("death.version", "版本信息", "查看死亡播报版本", "death version")));

    grouped.put(
        "world",
        List.of(
            cmd("city.preview", "预览城市", "预览附近城市与整体布局", "city preview"),
            cmd("city.list", "城市坐标", "列出全部城市坐标", "city list"),
            cmd("city.status", "生成状态", "查看地形生成状态", "city status"),
            cmd("city.config", "路网配置", "查看当前路网与寻路配置", "city config"),
            admin("city.generate", "生成城市/道路", "把城市与道路投影到世界（谨慎）", "city generate"),
            admin("city.cancel", "取消生成", "取消进行中的生成任务", "city cancel"),
            cmd("wildevent.list", "世界事件", "查看进行中的全服事件与倒计时", "wildevent list"),
            cmd(
                "dungeon.generate",
                "生成地牢",
                "生成并进入一座 PvE 地牢",
                "dungeon generate",
                arg("depth", "地牢深度", "整数 1-20", INTEGER))));

    grouped.put(
        "system",
        List.of(
            cmd("starrealm.status", "模组检测状态", "查看客户端模组识别状态", "starrealm status"),
            cmd("starrealm.download", "客户端下载提醒", "重新获取客户端下载提醒", "starrealm download"),
            cmd("starrealm.help", "命令帮助", "查看服务端命令帮助", "starrealm help"),
            cmd("starrealm.metrics", "运行指标", "查看 TPS 与玩法事件计数", "starrealm metrics"),
            cmd("starrealm.backup", "数据快照", "立即创建数据备份快照", "starrealm backup"),
            cmd("mount.list", "坐骑列表", "查看坐骑与解锁状态", "mount list"),
            cmd("radio", "电台提示", "查看电台与客户端安装提示", "radio")));

    grouped.put(
        "client",
        List.of(
            client("client.settings", "客户端设置", "打开画质/HUD/图形/光源设置面板", "open_settings"),
            client("client.hud_layout", "HUD 布局", "拖动调整各 HUD 元素的位置", "hud_layout"),
            client("client.hud", "显示/隐藏 HUD", "切换整套 HUD", "toggle_hud"),
            client(
                "client.tablist",
                "显示/隐藏 TAB 玩家列表",
                "关闭后按住 Tab 不再弹出玩家列表（本地即时生效，跨服一致）",
                "toggle_tablist"),
            client(
                "client.ragdoll", "显示/隐藏布娃娃物理", "关闭后受击不再播放物理倒地摆动（本地即时生效，跨服一致）", "toggle_ragdoll"),
            client("client.combat", "战斗模式", "一键收敛信息/聊天、突出性能/罗盘/小地图", "toggle_combat"),
            client("client.quality", "切换画质", "性能→平衡→高清→极致", "cycle_quality"),
            client("client.perf", "性能监控", "切换 FPS/Ping 显示", "toggle_perf"),
            client("client.graphics", "图形增强", "切换动态分辨率/锐化/光照", "toggle_graphics"),
            client("client.lights", "移动光源", "切换移动光源", "toggle_mobile_lights"),
            client("client.map", "打开地图", "打开国家/领土地图", "open_map"),
            client("client.markers", "地点标记", "管理地点标记", "open_markers"),
            client("client.view3d", "2D/3D 地图", "切换等距/顶视", "toggle_3d"),
            client("client.colorblind", "色盲模式", "切换地图色盲配色", "toggle_colorblind"),
            client("client.zoom_in", "放大地图", "放大地图缩放级别", "zoom_in"),
            client("client.zoom_out", "缩小地图", "缩小地图缩放级别", "zoom_out")));

    // 鲸鲸宠物（内置大肥鱼 Q 版宠物）：兑换/好感度/白米饭由服务端权威，客户端开关本地即时生效。
    grouped.put(
        "whale",
        List.of(
            client("client.whale", "显示/隐藏鲸鲸", "关闭后不再渲染鲸鲸宠物（本地即时生效，跨服一致）", "toggle_whale"),
            cmd("whale.status", "我的鲸鲸", "查看鲸鲸亲密度与好感度", "whale status"),
            cmd("whale.rice", "领取白米饭", "领一份白米饭喂鲸鲸（也可破坏成熟小麦/熔炉烧炼获得）", "whale rice"),
            cmd("whale.redeem", "兑换鲸鲸", "用兑换码领养鲸鲸（一次性/24小时有效），聊天输入 /whale redeem <码>", "whale")));

    List<MenuCategory> result = new ArrayList<>();
    result.add(new MenuCategory("client", "⚙ 客户端", "画质、HUD、地图与图形（无需输入指令）", grouped.get("client")));
    result.add(new MenuCategory("whale", "🐋 鲸鲸", "大肥鱼 Q 版宠物：兑换、好感度与白米饭", grouped.get("whale")));
    result.add(new MenuCategory("faction", "⚔ 阵营", "创建、加入、领地与外交", grouped.get("faction")));
    result.add(new MenuCategory("nation", "🏛 国家", "国家注册与区块归属", grouped.get("nation")));
    result.add(new MenuCategory("economy", "💰 经济", "金库、分红与资源点", grouped.get("economy")));
    result.add(new MenuCategory("quest", "📜 任务", "阵营任务与贡献", grouped.get("quest")));
    result.add(new MenuCategory("siege", "🛡 据点战", "宣战与战况", grouped.get("siege")));
    result.add(new MenuCategory("season", "🏆 赛季", "赛季信息与荣耀榜", grouped.get("season")));
    result.add(new MenuCategory("expedition", "🚩 远征", "跨服远征报名与战场", grouped.get("expedition")));
    result.add(new MenuCategory("chat", "💬 聊天", "频道、私聊与屏蔽", grouped.get("chat")));
    result.add(new MenuCategory("progress", "✦ 技能成就", "技能面板与成就", grouped.get("progress")));
    result.add(new MenuCategory("death", "☠ 死亡播报", "签到、统计与卷轴", grouped.get("death")));
    result.add(new MenuCategory("world", "🗺 地形", "城市与道路（部分需管理员）", grouped.get("world")));
    result.add(new MenuCategory("system", "❓ 系统", "模组状态与帮助", grouped.get("system")));
    return List.copyOf(result);
  }

  private MenuCatalog() {}
}
