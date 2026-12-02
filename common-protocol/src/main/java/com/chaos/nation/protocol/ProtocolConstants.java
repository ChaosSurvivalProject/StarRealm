package com.chaos.nation.protocol;

/** 协议全局常量。所有消息字段、长度上限与版本边界集中在此，文档与代码同源。 */
public final class ProtocolConstants {
  /** 自定义网络通道命名空间，避免与其他插件冲突。 */
  public static final String CHANNEL_NAMESPACE = "starrealm";

  public static final String CHANNEL_HANDSHAKE = CHANNEL_NAMESPACE + ":handshake";
  public static final String CHANNEL_DATA = CHANNEL_NAMESPACE + ":data";

  /** 客户端模组协商通道：Fabric C2S hello 与服务端/代理 S2C welcome/notice 共用。 */
  public static final String CHANNEL_MOD = CHANNEL_NAMESPACE + ":mod";

  /** 未检测到模组后，进服宽限期（毫秒）：超时仍未 hello 才提醒，避免误伤握手慢的玩家。 */
  public static final int MOD_GRACE_MS = 5_000;

  /** 模组提醒冷却（毫秒）：同一玩家两次提醒的最小间隔，防跨服/重连刷屏。 */
  public static final int MOD_NOTICE_COOLDOWN_MS = 120_000;

  /** 当前协议主版本：不兼容时拒绝启用高级界面。 */
  public static final int MAJOR_VERSION = 1;

  /** 当前协议次版本：小版本采用未知字段跳过与默认值兼容。0.1 电台控制面；0.2 阵营玩法；0.3 跨服聊天消息族。 */
  public static final int MINOR_VERSION = 3;

  /** 默认增量刷新周期（毫秒）。 */
  public static final int REFRESH_INTERVAL_MS = 60_000;

  /** 单包最大字节数，任何更大的包必须分片或拒绝。 */
  public static final int MAX_PACKET_BYTES = 1_048_576; // 1 MiB

  /** 超过该大小启用压缩。 */
  public static final int COMPRESSION_THRESHOLD = 16_384; // 16 KiB

  /** 字符串字段最大长度，防止超大包与内存滥用。 */
  public static final int MAX_STRING_LENGTH = 32_768;

  private ProtocolConstants() {}
}
