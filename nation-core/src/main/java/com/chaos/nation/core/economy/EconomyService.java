package com.chaos.nation.core.economy;

import com.chaos.nation.core.domain.Money;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.LongSupplier;

/**
 * 阵营经济服务：资源点产出 + 金库 + 分红，全部服务端权威。
 *
 * <p>经济守恒：采集产出通过 {@link Ledger} 复式记账——一笔"外部产出→阵营金库"交易，借贷相等； 分红是"金库→成员钱包"的转账，同样复式。全账本总额恒为守恒（校验可单测）。
 *
 * <p>反刷：单点储量上限 + 再生冷却 + 同玩家同点采集冷却（默认 2 秒）；产出按点上储量扣减， 储量非空才能采。杜绝无限采集与凭空增发。
 *
 * <p>纯 Java，可注入时钟，仓储以内部 Map（便于测试与无数据库部署），调用方据此下发/落库。
 */
public final class EconomyService {
  public enum Result {
    OK,
    SITE_NOT_FOUND,
    NOT_OWNER,
    NO_STOCK,
    HARVEST_COOLDOWN,
    INVALID_ARGUMENT,
    INSUFFICIENT_FUNDS,
    NOT_IN_FACTION
  }

  public record HarvestOutcome(Result result, Money amount, long journalId, int remainingStock) {}

  private record CooldownKey(String playerUuid, long siteId) {}

  private final Ledger ledger = new Ledger();
  private final Map<Long, ResourceSite> sites = new LinkedHashMap<>();
  private final Map<Long, String> treasuryAccounts = new HashMap<>(); // factionId -> accountId
  private final Map<String, String> walletAccounts = new HashMap<>(); // playerUuid -> accountId
  private final Map<Long, Long> factionOfSite = new HashMap<>();
  private final Map<CooldownKey, Long> lastHarvestMs = new HashMap<>();
  private final LongSupplier clock;
  private final long harvestCooldownMs;
  private final int harvestUnits; // 单次采集扣减的储量单位
  private final Money harvestYield; // 单次产出金额
  private final double dividendRate; // 分红比例（金库余额 * 比例）
  private long nextSiteId = 1;

  public EconomyService(
      LongSupplier clock,
      long harvestCooldownMs,
      int harvestUnits,
      Money harvestYield,
      double dividendRate) {
    if (harvestCooldownMs < 0 || harvestUnits < 1 || dividendRate < 0 || dividendRate > 1) {
      throw new IllegalArgumentException("经济参数非法");
    }
    this.clock = Objects.requireNonNull(clock, "clock");
    this.harvestCooldownMs = harvestCooldownMs;
    this.harvestUnits = harvestUnits;
    this.harvestYield = Objects.requireNonNull(harvestYield, "harvestYield");
    this.dividendRate = dividendRate;
  }

  /** 默认配置：2 秒冷却、单次扣 2 点储量、产出 20 分、分红比例 10%。 */
  public static EconomyService defaults() {
    return new EconomyService(System::currentTimeMillis, 2_000L, 2, Money.of(20), 0.10);
  }

  // ---------------------------------------------------------------- 账户

  /** 阵营金库账户（幂等：多次调用返回同一账户）。 */
  public String treasuryAccount(long factionId) {
    return treasuryAccounts.computeIfAbsent(factionId, id -> "treasury:" + id);
  }

  /** 成员钱包账户（幂等）。 */
  public String walletAccount(String playerUuid) {
    return walletAccounts.computeIfAbsent(playerUuid, id -> "wallet:" + id);
  }

  public Money treasuryBalance(long factionId) {
    return ledger.balanceOf(treasuryAccount(factionId));
  }

  public Money walletBalance(String playerUuid) {
    return ledger.balanceOf(walletAccount(playerUuid));
  }

  // ---------------------------------------------------------------- 资源点

  /** 在占领区块上放置资源点（服务端按地形生成时调用）。 */
  public long addSite(ResourceSite.Kind kind, int chunkX, int chunkZ, long factionId, long nowMs) {
    long id = nextSiteId++;
    sites.put(
        id,
        new ResourceSite(
            id, kind, chunkX, chunkZ, factionId, kind.baseUnits() * 10, 1, 30_000L, nowMs));
    factionOfSite.put(id, factionId);
    return id;
  }

  /** 采集：校验归属/储量/冷却，扣储量，复式记账产出进金库（无倍率，等价于 1.0）。 */
  public HarvestOutcome harvest(long siteId, String playerUuid, long factionId) {
    return harvest(siteId, playerUuid, factionId, 1.0);
  }

  /**
   * 采集（带产出倍率）：供赛季主题叠加经济修正（繁荣季×2 / 稀缺季×0.5 等）。
   *
   * <p>倍率只影响本次产出金额（借贷双方同步调整，守恒不受影响），不改变储量扣减与冷却。 倍率钳制为非负；结果至少 1 单位（产出为正时）避免主题修正后出现 0 收入。
   */
  public synchronized HarvestOutcome harvest(
      long siteId, String playerUuid, long factionId, double yieldMultiplier) {
    ResourceSite site = sites.get(siteId);
    if (site == null) return new HarvestOutcome(Result.SITE_NOT_FOUND, Money.ZERO, 0, 0);
    if (site.ownerFactionId() != factionId) {
      return new HarvestOutcome(Result.NOT_OWNER, Money.ZERO, 0, site.remaining());
    }
    if (site.remaining() < harvestUnits) {
      return new HarvestOutcome(Result.NO_STOCK, Money.ZERO, 0, site.remaining());
    }
    long now = clock.getAsLong();
    CooldownKey key = new CooldownKey(playerUuid, siteId);
    Long last = lastHarvestMs.get(key);
    if (last != null && now - last < harvestCooldownMs) {
      return new HarvestOutcome(Result.HARVEST_COOLDOWN, Money.ZERO, 0, site.remaining());
    }
    // 赛季主题倍率只改本次产出金额，借贷双方同步，守恒不受影响。
    double mult = Math.max(0.0, yieldMultiplier);
    Money effectiveYield =
        harvestYield.units() <= 0
            ? Money.ZERO
            : Money.of(Math.max(1L, Math.round(harvestYield.units() * mult)));
    // 先记账再扣储量：记账失败时储量分毫未动，无需回滚再生时间戳。
    // 复式记账：外部产出(负=贷方来源) -> 金库(正=借方)。总额守恒。
    String treasury = treasuryAccount(factionId);
    long journalId;
    try {
      journalId =
          ledger.post(
              "harvest:" + siteId + ":" + playerUuid + ":" + now,
              "资源点采集 " + site.kind().display(),
              List.of(
                  new Ledger.Entry(treasury, effectiveYield, site.kind().display() + "产出"),
                  new Ledger.Entry("EXTERNAL", Money.of(-effectiveYield.units()), "自然资源产出")),
              now);
    } catch (RuntimeException e) {
      return new HarvestOutcome(Result.INVALID_ARGUMENT, Money.ZERO, 0, site.remaining());
    }
    // 记账成功后扣储量（前面已校验 remaining >= harvestUnits，此处必成功）。
    site.harvest(harvestUnits);
    lastHarvestMs.put(key, now);
    return new HarvestOutcome(Result.OK, effectiveYield, journalId, site.remaining());
  }

  /** 金库分红（基准权重 1.0）：按余额 * 比例转给成员钱包（复式记账，守恒）。 */
  public Money dividend(long factionId, String playerUuid) {
    return dividend(factionId, playerUuid, 1.0);
  }

  /** 分红权重硬上限：贡献再高最多拿基准的 2 倍，杜绝少数人套空金库。 */
  public static final double MAX_DIVIDEND_WEIGHT = 2.0;

  /**
   * 贡献度换分红权重：基准 1.0，每 100 贡献点 +0.5，封顶 {@link #MAX_DIVIDEND_WEIGHT}。
   *
   * <p>让"多劳多得"落地（此前文档声称贡献决定分红权重，但代码是固定比例平分）， 同时硬上限防止贡献刷子套空金库。
   */
  public static double contributionWeight(int contribution) {
    if (contribution <= 0) return 1.0;
    return Math.min(MAX_DIVIDEND_WEIGHT, 1.0 + contribution / 200.0);
  }

  /** 金库分红（带贡献权重）：按 余额 × 比例 × 权重 转给成员钱包，复式记账守恒。 权重钳制到 [1.0, MAX_DIVIDEND_WEIGHT]；金额仍不超过金库余额，不会超发。 */
  public synchronized Money dividend(long factionId, String playerUuid, double weight) {
    Money balance = treasuryBalance(factionId);
    double w = Math.max(1.0, Math.min(MAX_DIVIDEND_WEIGHT, weight));
    long units = (long) (balance.units() * dividendRate * w);
    units = Math.min(units, balance.units()); // 永不超过金库余额
    if (units <= 0) return Money.ZERO;
    Money amount = Money.of(units);
    try {
      ledger.post(
          "dividend:" + factionId + ":" + playerUuid + ":" + clock.getAsLong(),
          "阵营分红",
          List.of(
              new Ledger.Entry(walletAccount(playerUuid), amount, "分红"),
              new Ledger.Entry(treasuryAccount(factionId), Money.of(-units), "分红支出")),
          clock.getAsLong());
    } catch (RuntimeException ignored) {
      return Money.ZERO;
    }
    return amount;
  }

  /** 金库支出（宣战/升级等）：目标账户收款，守恒。 */
  public synchronized boolean spend(long factionId, String toAccount, Money amount, String reason) {
    if (amount.isNegative() || amount.isZero()) return false;
    if (treasuryBalance(factionId).units() < amount.units()) return false;
    try {
      ledger.post(
          "spend:" + factionId + ":" + toAccount + ":" + reason + ":" + clock.getAsLong(),
          reason,
          List.of(
              new Ledger.Entry(toAccount, amount, reason),
              new Ledger.Entry(treasuryAccount(factionId), Money.of(-amount.units()), reason)),
          clock.getAsLong());
      return true;
    } catch (RuntimeException ignored) {
      return false;
    }
  }

  /** 外部收入注入金库（任务奖励/赛季奖励等），复式记账守恒。 */
  public synchronized boolean creditExternal(long factionId, Money amount, String reason) {
    if (amount.isNegative() || amount.isZero()) return false;
    try {
      ledger.post(
          "credit:" + factionId + ":" + reason + ":" + clock.getAsLong(),
          reason,
          List.of(
              new Ledger.Entry(treasuryAccount(factionId), amount, reason),
              new Ledger.Entry("EXTERNAL", Money.of(-amount.units()), reason)),
          clock.getAsLong());
      return true;
    } catch (RuntimeException ignored) {
      return false;
    }
  }

  /** 推进所有资源点再生。 */
  public synchronized int tickRegeneration(long nowMs) {
    int changed = 0;
    for (ResourceSite site : sites.values()) {
      if (site.regenerate(nowMs)) changed++;
    }
    return changed;
  }

  /** 全账本守恒校验（供启动自检与单测）。 */
  public boolean conservationOk() {
    return ledger.validateConservation();
  }

  // ---------------------------------------------------------------- 查询

  public ResourceSite site(long id) {
    return sites.get(id);
  }

  public Collection<ResourceSite> sites() {
    return Collections.unmodifiableCollection(sites.values());
  }

  public List<ResourceSite> sitesOf(long factionId) {
    List<ResourceSite> out = new ArrayList<>();
    for (ResourceSite s : sites.values()) if (s.ownerFactionId() == factionId) out.add(s);
    return Collections.unmodifiableList(out);
  }

  public void transferSiteOwnership(long siteId, long newFactionId) {
    ResourceSite site = sites.get(siteId);
    if (site == null) return;
    // 归属变更通过重建站点实现（字段不可变设计），保留储量。
    ResourceSite replaced =
        new ResourceSite(
            site.id(),
            site.kind(),
            site.chunkX(),
            site.chunkZ(),
            newFactionId,
            site.capacity(),
            1,
            30_000L,
            clock.getAsLong());
    replaced.restore(site.remaining(), site.version() + 1, clock.getAsLong());
    sites.put(siteId, replaced);
    factionOfSite.put(siteId, newFactionId);
  }

  public long nextSiteId() {
    return nextSiteId;
  }
}
