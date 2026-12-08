package com.chaos.nation.core.creative;

import java.util.HashMap;
import java.util.Map;

/** 红名悬赏令（v3.8.1）：红名被击杀不掉装备，而是掉"悬赏凭证"，凭证可去驿站兑换通缉皮肤。 把杀人惩罚从"扣物"变成"内容产出"，减少挫败感又保留威慑。纯 Java 可单测。 */
public final class BountyService {
  /** 玩家 -> 悬赏凭证数。 */
  private final Map<String, Integer> vouchers = new HashMap<>();

  /** 玩家 -> 是否已兑换通缉皮肤（一次性）。 */
  private final Map<String, Boolean> skinClaimed = new HashMap<>();

  public enum Result {
    OK,
    ALREADY_CLAIMED,
    INSUFFICIENT
  }

  /** 红名被击杀：产生一张悬赏凭证给击杀者。 */
  public void onRedNameKilled(String killerUuid) {
    if (killerUuid == null) return;
    vouchers.merge(killerUuid, 1, Integer::sum);
  }

  public int vouchers(String playerUuid) {
    return vouchers.getOrDefault(playerUuid, 0);
  }

  /** 驿站兑换通缉皮肤：消耗 N 张凭证（默认 3），一次性。 兑换后多余凭证保留，可再次用于其它兑换（此处皮肤仅一次）。 */
  public Result redeemSkin(String playerUuid, int cost) {
    if (playerUuid == null || cost <= 0) return Result.INSUFFICIENT;
    if (Boolean.TRUE.equals(skinClaimed.get(playerUuid))) return Result.ALREADY_CLAIMED;
    if (vouchers.getOrDefault(playerUuid, 0) < cost) return Result.INSUFFICIENT;
    vouchers.put(playerUuid, vouchers.get(playerUuid) - cost);
    skinClaimed.put(playerUuid, true);
    return Result.OK;
  }

  public boolean hasSkin(String playerUuid) {
    return Boolean.TRUE.equals(skinClaimed.get(playerUuid));
  }
}
