package com.chaos.nation.ai;

import java.util.Objects;

/**
 * NPC 真实性格：五个 0-100 维度 + 一个主观动机。性格会注入 AI 决策 prompt， 让每个 NPC 对同一情境给出不同但符合设定的反应（勇敢的防守、谨慎的后撤、贪婪的谈判等）。
 *
 * <p>纯 Java 可测；由服务端持久化到 npcs.personality 字段（JSON 序列化）。
 */
public final class NpcPersonality {
  /** 五维度：勇敢、勤劳、社交、谨慎、贪婪。 */
  public record Traits(int bravery, int diligence, int sociability, int caution, int greed) {
    public Traits {
      bravery = clamp(bravery);
      diligence = clamp(diligence);
      sociability = clamp(sociability);
      caution = clamp(caution);
      greed = clamp(greed);
    }

    private static int clamp(int v) {
      return Math.max(0, Math.min(100, v));
    }
  }

  private final String name;
  private final Traits traits;
  private final String motive;

  public NpcPersonality(String name, Traits traits, String motive) {
    this.name = Objects.requireNonNull(name, "name");
    this.traits = Objects.requireNonNull(traits, "traits");
    this.motive = motive == null ? "" : motive;
  }

  public String name() {
    return name;
  }

  public Traits traits() {
    return traits;
  }

  public String motive() {
    return motive;
  }

  /** 生成注入 AI 的性格提示词（简体中文，约束模型保持人设一致）。 */
  public String toPrompt() {
    return "你是 NPC「"
        + name
        + "」。性格维度(0-100)：勇敢="
        + traits.bravery()
        + " 勤劳="
        + traits.diligence()
        + " 社交="
        + traits.sociability()
        + " 谨慎="
        + traits.caution()
        + " 贪婪="
        + traits.greed()
        + "。核心动机："
        + (motive.isEmpty() ? "守护自己的家园" : motive)
        + "。决策必须符合上述性格——高勇敢倾向防守/迎战，高谨慎倾向回避/上报，"
        + "高贪婪倾向权衡收益，高社交倾向沟通。reason 用第一人称、体现性格口吻。";
  }

  /** 预设性格：随机生成时可挑选，保证每个 NPC 性格不同。 */
  public static NpcPersonality defaultGuard() {
    return new NpcPersonality("守卫", new Traits(80, 60, 40, 65, 20), "守护城门与居民");
  }

  public static NpcPersonality timidMerchant() {
    return new NpcPersonality("商人", new Traits(20, 70, 85, 80, 90), "多做买卖、少惹麻烦");
  }

  public static NpcPersonality boldScout() {
    return new NpcPersonality("斥候", new Traits(90, 50, 30, 25, 35), "探明未知、报告敌情");
  }

  public static NpcPersonality lazyArtisan() {
    return new NpcPersonality("工匠", new Traits(30, 25, 55, 50, 45), "能歇就歇、手艺拿来换钱");
  }
}
