package com.chaos.nation.plugin.config;

import org.bukkit.configuration.file.FileConfiguration;

/** 配置热校验：非法值使插件安全关闭而不是带病运行。 */
public final class PluginConfig {
  public record DbSettings(
      String host,
      int port,
      String name,
      String user,
      String password,
      int poolMax,
      int asyncBatchSize,
      int asyncFlushMs) {}

  public record ServerSettings(String serverId, boolean nationServer) {}

  public record MapSettings(int refreshIntervalMs, int maxPacketBytes) {}

  /** NPC 设置：maxPerNation 服务端硬限制；memoryCapacity/memoryPromptLimit 控制记忆规模。 */
  public record NpcSettings(
      int maxPerNation,
      String aiModelKey,
      long dailyCostLimitUnits,
      int memoryCapacity,
      int memoryPromptLimit) {}

  /**
   * AI 供应商设置（配置驱动，密钥明文不入配置）。
   *
   * <ul>
   *   <li>{@code useOfficial} 是否启用官方内置免费 API（密钥混淆内置于 jar，配置里看不到），默认 true。
   *   <li>{@code customKey/customBaseUrl/customModel} 用户自填 API，非空时作为最高优先级覆盖官方内置； 这是用户自己的密钥，由运维自行填入
   *       config.yml，不属于官方内置密钥。
   *   <li>{@code useLocal} 是否启用本地 7B（Ollama）断网兜底，默认 true；未装 Ollama 时自动跳过不阻断。
   * </ul>
   */
  public record AiSettings(
      boolean useOfficial,
      String customKey,
      String customBaseUrl,
      String customModel,
      boolean useLocal,
      String localBaseUrl,
      String localModel) {}

  /**
   * 客户端模组协商设置（三端分工的服务端部分）。
   *
   * <ul>
   *   <li>{@code downloadUrl} 默认指向官方 Releases 聚合页（真实落点），可用环境变量覆盖；绝不编造具体资产直链。
   *   <li>{@code kickIfMissing} 默认 false：未安装只提醒、不踢出、不锁玩法。
   *   <li>{@code graceSeconds} 宽限期：进服后等待 Hello 的时间，避免误伤握手慢的玩家。
   * </ul>
   */
  public record ClientModSettings(
      boolean enabled,
      String downloadUrl,
      int graceSeconds,
      int noticeCooldownSeconds,
      boolean kickIfMissing,
      String noticeMessage,
      String welcomeMessage) {}

  /** 官方 Releases 聚合页：真实存在的下载落点，运营可改环境变量指向自有镜像/资源中心。 */
  public static final String DEFAULT_CLIENT_DOWNLOAD_URL =
      "https://github.com/ChaosSurvivalProject/StarRealm/releases";

  /**
   * 电台设置（一期骨架）。
   *
   * <ul>
   *   <li>{@code clientDownloadUrl} 默认空 = <strong>待运营补齐</strong>：必须先建 Releases/资源中心下载项 再把真实 URL
   *       填进来。严禁编造、占位或猜测 URL；为空时提示骨架只发文案不发链接。
   *   <li>距离/增益/半径为游戏化参数，<strong>需实测标定</strong>，非已验证数字。
   *   <li>{@code crossServerEnabled} 默认 false，等阶段 7 多服集成演练完成才开放。
   * </ul>
   */
  public record RadioSettings(
      boolean enabled,
      String clientDownloadUrl,
      boolean crossServerEnabled,
      String defaultFactionScope,
      double designRadiusBlocks,
      double environmentLossDb,
      double lossPerOpaqueChunkDb,
      int transmitSessionSeconds,
      int promptCooldownSeconds) {}

  /**
   * 地形生成设置（城市/道路，层叠在原版地形之上，不替换区块生成器）。
   *
   * <ul>
   *   <li>{@code worldName} 目标世界；{@code autoPopulate} 是否给新区块挂 BlockPopulator（尽力而为）。
   *   <li>{@code clearHeight} 城市地基向上清空的高度，用于控制树木/旧建筑残留。
   * </ul>
   */
  public record WorldGenSettings(
      boolean enabled,
      String worldName,
      boolean autoPopulate,
      long seed,
      int worldRadius,
      int minSpacing,
      int maxSpacing,
      int spawnClearRadius,
      int roadWidth,
      int pathWidth,
      int foundationHeight,
      int clearHeight,
      // ---- 路网/寻路（借鉴 RoadWeaver）----
      String networkAlgorithm,
      double axisBias,
      double minAngleDeg,
      int degreeCap,
      boolean pathfinding,
      int pathStep,
      String curveMode,
      boolean bridges,
      boolean decorations,
      double elevationWeight,
      double deviationWeight,
      double waterWeight,
      int bridgeMinDepth) {

    /** 把字符串配置映射为领域层路网参数；非法枚举由 NetworkSettings 构造器抛错。 */
    public com.chaos.nation.core.worldgen.NetworkSettings networkSettings() {
      com.chaos.nation.core.worldgen.NetworkAlgorithm algo =
          com.chaos.nation.core.worldgen.NetworkAlgorithm.valueOf(networkAlgorithm);
      com.chaos.nation.core.worldgen.CurveMode curve =
          com.chaos.nation.core.worldgen.CurveMode.valueOf(curveMode);
      return new com.chaos.nation.core.worldgen.NetworkSettings(
          algo,
          0,
          2,
          1.8,
          minAngleDeg,
          degreeCap,
          axisBias,
          pathfinding,
          pathStep,
          curve,
          bridges,
          decorations,
          elevationWeight,
          deviationWeight,
          waterWeight);
    }
  }

  private final DbSettings db;
  private final ServerSettings server;
  private final MapSettings map;
  private final NpcSettings npc;
  private final AiSettings ai;
  private final RadioSettings radio;
  private final ClientModSettings clientMod;
  private final WorldGenSettings worldGen;

  public PluginConfig(FileConfiguration c) {
    this.db =
        new DbSettings(
            env("NATION_DB_HOST", c.getString("database.host", "localhost")),
            c.getInt("database.port", 3306),
            c.getString("database.name", "nation_realm"),
            env("NATION_DB_USER", c.getString("database.user", "nation")),
            env("NATION_DB_PASS", c.getString("database.password", "")),
            c.getInt("database.pool-max", 16),
            c.getInt("database.async-batch-size", 512),
            c.getInt("database.async-flush-ms", 1000));
    this.server =
        new ServerSettings(
            c.getString("server.server-id", "nation-1"),
            c.getBoolean("server.nation-server", true));
    this.map =
        new MapSettings(
            c.getInt("map.refresh-interval-ms", 60000), c.getInt("map.max-packet-bytes", 1048576));
    this.npc =
        new NpcSettings(
            c.getInt("npc.max-per-nation", 80),
            c.getString("npc.ai-model-key", "agnes-2.5-flash"),
            c.getLong("npc.daily-cost-limit-units", 100000),
            c.getInt("npc.memory-capacity", 32),
            c.getInt("npc.memory-prompt-limit", 6));
    // 官方内置密钥不在此读取（混淆内置于 jar）；这里只读取开关与用户自填项。
    this.ai =
        new AiSettings(
            c.getBoolean("ai.use-official", true),
            blankToNull(c.getString("ai.custom-api-key", "")),
            blankToNull(c.getString("ai.custom-base-url", "")),
            blankToNull(c.getString("ai.custom-model", "")),
            c.getBoolean("ai.use-local", true),
            blankToNull(c.getString("ai.local-base-url", "")),
            blankToNull(c.getString("ai.local-model", "")));
    this.radio =
        new RadioSettings(
            c.getBoolean("radio.enabled", true),
            // 默认空：下载链接无落点（Releases 为空），待运营补齐；绝不编造 URL。
            c.getString("radio.client-download-url", ""),
            c.getBoolean("radio.cross-server.enabled", false), // 默认关闭，等阶段 7
            c.getString("radio.default-faction-scope", "FACTION"),
            c.getDouble("radio.design-radius-blocks", 256.0), // 需实测标定
            c.getDouble("radio.environment-loss-db", 12.0), // 需实测标定
            c.getDouble("radio.loss-per-opaque-chunk-db", 6.0), // 需实测标定
            c.getInt("radio.transmit-session-seconds", 30), // 短时票据建议 30s
            c.getInt("radio.prompt-cooldown-seconds", 600)); // 进服提示防刷屏冷却
    this.clientMod =
        new ClientModSettings(
            c.getBoolean("client-mod.enabled", true),
            env(
                "NATION_CLIENT_DOWNLOAD_URL",
                c.getString("client-mod.download-url", DEFAULT_CLIENT_DOWNLOAD_URL)),
            c.getInt("client-mod.grace-seconds", 5),
            c.getInt("client-mod.notice-cooldown-seconds", 120),
            c.getBoolean("client-mod.kick-if-missing", false), // 默认只提醒不踢出
            c.getString(
                "client-mod.notice-message",
                "检测到你未安装 StarRealm 客户端模组：地图/HUD/跨服聊天等增强功能不可用，安装后可获得完整体验（不安装不影响进服与基础玩法）。"),
            c.getString("client-mod.welcome-message", "已识别 StarRealm 客户端模组，增强功能已启用。"));
    this.worldGen =
        new WorldGenSettings(
            c.getBoolean("world-gen.enabled", false),
            c.getString("world-gen.world-name", "world"),
            c.getBoolean("world-gen.auto-populate", false),
            c.getLong("world-gen.seed", 20261203L),
            c.getInt("world-gen.world-radius", 2048),
            c.getInt("world-gen.min-spacing", 340),
            c.getInt("world-gen.max-spacing", 520),
            c.getInt("world-gen.spawn-clear-radius", 96),
            c.getInt("world-gen.road-width", 5),
            c.getInt("world-gen.path-width", 3),
            c.getInt("world-gen.foundation-height", 0),
            c.getInt("world-gen.clear-height", 24),
            c.getString("world-gen.network-algorithm", "RNG").toUpperCase(),
            c.getDouble("world-gen.axis-bias", 0.35),
            c.getDouble("world-gen.min-angle-deg", 40.0),
            c.getInt("world-gen.degree-cap", 3),
            c.getBoolean("world-gen.pathfinding", true),
            c.getInt("world-gen.path-step", 8),
            c.getString("world-gen.curve-mode", "CATMULL_ROM").toUpperCase(),
            c.getBoolean("world-gen.bridges", true),
            c.getBoolean("world-gen.decorations", true),
            c.getDouble("world-gen.elevation-weight", 80.0),
            c.getDouble("world-gen.deviation-weight", 0.5),
            c.getDouble("world-gen.water-weight", 12.0),
            c.getInt("world-gen.bridge-min-depth", 2));
    validate();
  }

  private static String env(String key, String fallback) {
    String v = System.getenv(key);
    return (v == null || v.isBlank()) ? fallback : v;
  }

  private static String blankToNull(String v) {
    return (v == null || v.isBlank()) ? null : v.trim();
  }

  /** 校验失败抛 IllegalArgumentException，插件 onEnable 捕获后安全关闭。 */
  private void validate() {
    if (db.port() <= 0 || db.port() > 65535) throw new IllegalArgumentException("database.port 非法");
    if (db.poolMax() < 1) throw new IllegalArgumentException("database.pool-max 必须 >= 1");
    if (db.asyncBatchSize() < 1 || db.asyncFlushMs() < 50)
      throw new IllegalArgumentException("异步批处理参数非法");
    if (npc.maxPerNation() < 1 || npc.maxPerNation() > 80)
      throw new IllegalArgumentException("npc.max-per-nation 必须在 1..80（服务端硬上限 80）");
    if (map.refreshIntervalMs() < 1000) throw new IllegalArgumentException("地图刷新周期过短");
    // 电台一期骨架校验：跨服默认关；参数需为正；票据/冷却须为正。
    if (radio.crossServerEnabled()) {
      // 允许显式打开，但阶段 7 未演练前默认关闭；此处不强制拒绝，仅提示由运维负责。
    }
    if (radio.designRadiusBlocks() <= 0
        || radio.environmentLossDb() < 0
        || radio.lossPerOpaqueChunkDb() < 0) {
      throw new IllegalArgumentException("radio 链路参数非法");
    }
    if (radio.transmitSessionSeconds() <= 0 || radio.promptCooldownSeconds() <= 0) {
      throw new IllegalArgumentException("radio 票据/冷却秒数必须为正");
    }
    // 下载链接为空是允许的（待运营补齐），但不接受占位符/猜测串。
    if (!radio.clientDownloadUrl().isBlank()) {
      String u = radio.clientDownloadUrl().trim().toLowerCase();
      if (!u.startsWith("https://") && !u.startsWith("http://")) {
        throw new IllegalArgumentException("radio.client-download-url 必须是 http(s) URL");
      }
      if (u.contains("example.com") || u.contains("todo") || u.contains("placeholder")) {
        throw new IllegalArgumentException("radio.client-download-url 不得为占位链接");
      }
    }
    // 客户端模组协商校验：宽限期/冷却为正；下载链接为空允许（只发文案），非空必须是合法 http(s)。
    if (clientMod.graceSeconds() <= 0 || clientMod.noticeCooldownSeconds() <= 0) {
      throw new IllegalArgumentException("client-mod 宽限期/冷却秒数必须为正");
    }
    if (!clientMod.downloadUrl().isBlank()) {
      String u = clientMod.downloadUrl().trim().toLowerCase();
      if (!u.startsWith("https://") && !u.startsWith("http://")) {
        throw new IllegalArgumentException("client-mod.download-url 必须是 http(s) URL");
      }
      if (u.contains("example.com") || u.contains("todo") || u.contains("placeholder")) {
        throw new IllegalArgumentException("client-mod.download-url 不得为占位链接");
      }
    }
    // 地形生成校验：默认关闭（不改动已有世界），开启后间距/宽度/清空高度必须合法。
    if (worldGen.enabled()) {
      if (worldGen.worldName() == null || worldGen.worldName().isBlank()) {
        throw new IllegalArgumentException("world-gen.world-name 不得为空");
      }
      if (worldGen.minSpacing() <= 0
          || worldGen.maxSpacing() < worldGen.minSpacing()
          || worldGen.worldRadius() <= 0) {
        throw new IllegalArgumentException("world-gen 间距/半径非法");
      }
      if (worldGen.roadWidth() < 1 || worldGen.pathWidth() < 1 || worldGen.clearHeight() < 0) {
        throw new IllegalArgumentException("world-gen 道路宽度/清空高度非法");
      }
      // 路网/寻路参数校验（与领域层 NetworkSettings 约束一致）。
      if (worldGen.axisBias() < 0 || worldGen.axisBias() > 1) {
        throw new IllegalArgumentException("world-gen.axis-bias 必须在 [0,1]");
      }
      if (worldGen.minAngleDeg() < 0 || worldGen.minAngleDeg() > 89) {
        throw new IllegalArgumentException("world-gen.min-angle-deg 必须在 [0,89]");
      }
      if (worldGen.degreeCap() < 1 || worldGen.pathStep() < 1 || worldGen.bridgeMinDepth() < 1) {
        throw new IllegalArgumentException(
            "world-gen degree-cap/path-step/bridge-min-depth 必须 >= 1");
      }
      if (worldGen.elevationWeight() < 0
          || worldGen.deviationWeight() < 0
          || worldGen.waterWeight() < 0) {
        throw new IllegalArgumentException("world-gen 寻路权重不得为负");
      }
      try {
        worldGen.networkSettings();
      } catch (IllegalArgumentException e) {
        throw new IllegalArgumentException("world-gen 算法/曲线模式非法: " + e.getMessage());
      }
    }
  }

  public DbSettings db() {
    return db;
  }

  public ServerSettings server() {
    return server;
  }

  public MapSettings map() {
    return map;
  }

  public NpcSettings npc() {
    return npc;
  }

  public AiSettings ai() {
    return ai;
  }

  public RadioSettings radio() {
    return radio;
  }

  public ClientModSettings clientMod() {
    return clientMod;
  }

  public WorldGenSettings worldGen() {
    return worldGen;
  }
}
