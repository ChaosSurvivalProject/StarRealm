package com.chaos.nation.protocol;

import java.util.Objects;

/** 协议版本三元组：主版本 / 次版本 / 模组版本。 主版本不同 -> 不兼容；主版本相同、次版本不同 -> 尽力兼容（未知字段跳过）。 */
public final class ProtocolVersion {
  private final int major;
  private final int minor;
  private final String modVersion;
  private final String serverBuild;

  public ProtocolVersion(int major, int minor, String modVersion, String serverBuild) {
    this.major = major;
    this.minor = minor;
    this.modVersion = Objects.requireNonNull(modVersion, "modVersion");
    this.serverBuild = serverBuild == null ? "" : serverBuild;
  }

  public int major() {
    return major;
  }

  public int minor() {
    return minor;
  }

  public String modVersion() {
    return modVersion;
  }

  public String serverBuild() {
    return serverBuild;
  }

  /** 主版本必须完全一致，否则拒绝启用高级界面。 */
  public boolean compatibleWith(ProtocolVersion other) {
    return other != null && this.major == other.major;
  }

  /**
   * 判断本端能否安全地向 peer 发送数据包。
   *
   * <p>次版本更高的一方解析能力更强，能够跳过未知字段；次版本较低的一方无法解析新字段。 因此只有当本端次版本不高于对端时才可以安全发送，即 {@code this.minor <=
   * peer.minor}。
   */
  public boolean canSendTo(ProtocolVersion peer) {
    return compatibleWith(peer) && this.minor <= peer.minor;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) return true;
    if (!(o instanceof ProtocolVersion)) return false;
    ProtocolVersion that = (ProtocolVersion) o;
    return major == that.major
        && minor == that.minor
        && modVersion.equals(that.modVersion)
        && serverBuild.equals(that.serverBuild);
  }

  @Override
  public int hashCode() {
    return Objects.hash(major, minor, modVersion, serverBuild);
  }

  @Override
  public String toString() {
    return "ProtocolVersion{major="
        + major
        + ", minor="
        + minor
        + ", mod='"
        + modVersion
        + "', build='"
        + serverBuild
        + "'}";
  }
}
