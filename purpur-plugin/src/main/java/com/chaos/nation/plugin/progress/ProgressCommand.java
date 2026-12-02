package com.chaos.nation.plugin.progress;

import com.chaos.nation.core.achievement.Achievement;
import com.chaos.nation.core.achievement.AchievementCategory;
import com.chaos.nation.core.achievement.AchievementRank;
import com.chaos.nation.core.skills.SkillType;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

/** /skill 与 /ach 命令：技能面板、排行、成就列表与成就等级。 */
public final class ProgressCommand implements CommandExecutor, TabCompleter {
  private enum Kind {
    SKILL,
    ACHIEVEMENT
  }

  private final Kind kind;
  private final ProgressionManager manager;
  private final MiniMessage mm = MiniMessage.miniMessage();

  public ProgressCommand(Kind kind, ProgressionManager manager) {
    this.kind = kind;
    this.manager = manager;
  }

  public static ProgressCommand skill(ProgressionManager m) {
    return new ProgressCommand(Kind.SKILL, m);
  }

  public static ProgressCommand achievement(ProgressionManager m) {
    return new ProgressCommand(Kind.ACHIEVEMENT, m);
  }

  @Override
  public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
    if (kind == Kind.SKILL) return handleSkill(sender, args);
    return handleAch(sender, args);
  }

  private boolean handleSkill(CommandSender sender, String[] args) {
    if (!(sender instanceof Player p)) {
      sender.sendMessage("该命令只能由玩家使用");
      return true;
    }
    var book = manager.skills().book(p.getUniqueId());
    if (args.length == 0 || args[0].equalsIgnoreCase("panel")) {
      p.sendMessage(mm.deserialize("<gold><bold>✦ 技能面板</bold></gold>"));
      for (SkillType t : SkillType.values()) {
        p.sendMessage(
            mm.deserialize(
                t.color()
                    + t.displayName()
                    + " Lv."
                    + book.level(t)
                    + " <gray>("
                    + book.xp(t)
                    + " XP)</gray>"));
      }
      p.sendMessage(
          mm.deserialize("<gray>总战力：" + book.totalPower() + "　/skill top <技能> 查看排行</gray>"));
      return true;
    }
    if (args[0].equalsIgnoreCase("top") && args.length >= 2) {
      SkillType t = SkillType.fromKey(args[1]);
      if (t == null) {
        p.sendMessage(mm.deserialize("<red>未知技能：" + args[1] + "</red>"));
        return true;
      }
      p.sendMessage(mm.deserialize("<gold><bold>✦ " + t.displayName() + " 排行</bold></gold>"));
      int rank = 1;
      for (var r : manager.skills().top(t, 10)) {
        String name =
            manager.plugin().getServer().getPlayer(r.playerId()) != null
                ? manager.plugin().getServer().getPlayer(r.playerId()).getName()
                : r.playerId().toString().substring(0, 8);
        p.sendMessage(
            mm.deserialize(
                "<gray>#"
                    + rank++
                    + " </gray><white>"
                    + name
                    + "</white> <gold>Lv."
                    + r.level()
                    + "</gold> <gray>("
                    + r.xp()
                    + " XP)</gray>"));
      }
      return true;
    }
    p.sendMessage(mm.deserialize("<gray>用法：/skill [panel|top <技能>]</gray>"));
    return true;
  }

  private boolean handleAch(CommandSender sender, String[] args) {
    if (!(sender instanceof Player p)) {
      sender.sendMessage("该命令只能由玩家使用");
      return true;
    }
    var ledger = manager.achievements().ledger(p.getUniqueId());
    if (args.length == 0 || args[0].equalsIgnoreCase("panel")) {
      AchievementRank rank = manager.achievements().rank(p.getUniqueId());
      p.sendMessage(
          mm.deserialize(
              "<gold><bold>✦ 成就等级："
                  + rank.title()
                  + "</bold></gold> <gray>成就点 "
                  + ledger.points()
                  + "　已解锁 "
                  + ledger.unlocked().size()
                  + "/"
                  + manager.achievements().catalog().size()
                  + "</gray>"));
      p.sendMessage(
          mm.deserialize(
              "<gray>进度："
                  + String.format("%.0f%%", rank.progress(ledger.points()) * 100)
                  + "　/ach list [分类] 查看成就　/ach top 排行</gray>"));
      return true;
    }
    if (args[0].equalsIgnoreCase("list")) {
      AchievementCategory filter = null;
      if (args.length >= 2) {
        try {
          filter = AchievementCategory.valueOf(args[1].toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ignored) {
        }
      }
      p.sendMessage(mm.deserialize("<gold><bold>✦ 成就列表</bold></gold>"));
      for (Achievement a : manager.achievements().catalog().all()) {
        if (filter != null && a.category() != filter) continue;
        if (a.secret() && !ledger.has(a.id())) continue;
        String mark = ledger.has(a.id()) ? "<green>✔</green>" : "<gray>✘</gray>";
        p.sendMessage(
            mm.deserialize(
                mark
                    + " "
                    + a.rarity().color()
                    + a.name()
                    + " <gray>— "
                    + a.description()
                    + " ("
                    + a.points()
                    + "点)</gray>"));
      }
      return true;
    }
    if (args[0].equalsIgnoreCase("top")) {
      p.sendMessage(mm.deserialize("<gold><bold>✦ 成就点排行</bold></gold>"));
      int rank = 1;
      for (var r : manager.achievements().top(10)) {
        String name =
            manager.plugin().getServer().getPlayer(r.playerId()) != null
                ? manager.plugin().getServer().getPlayer(r.playerId()).getName()
                : r.playerId().toString().substring(0, 8);
        p.sendMessage(
            mm.deserialize(
                "<gray>#"
                    + rank++
                    + " </gray><white>"
                    + name
                    + "</white> <gold>"
                    + r.points()
                    + " 点</gold> <gray>("
                    + r.unlocked()
                    + " 项)</gray>"));
      }
      return true;
    }
    p.sendMessage(mm.deserialize("<gray>用法：/ach [panel|list [分类]|top]</gray>"));
    return true;
  }

  @Override
  public List<String> onTabComplete(
      CommandSender sender, Command command, String alias, String[] args) {
    List<String> out = new ArrayList<>();
    if (kind == Kind.SKILL) {
      if (args.length == 1) out.addAll(List.of("panel", "top"));
      else if (args.length == 2 && args[0].equalsIgnoreCase("top")) {
        for (SkillType t : SkillType.values()) out.add(t.key());
      }
    } else {
      if (args.length == 1) out.addAll(List.of("panel", "list", "top"));
      else if (args.length == 2 && args[0].equalsIgnoreCase("list")) {
        for (AchievementCategory c : AchievementCategory.values())
          out.add(c.name().toLowerCase(Locale.ROOT));
      }
    }
    return out;
  }
}
