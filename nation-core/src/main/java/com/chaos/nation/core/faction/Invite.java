package com.chaos.nation.core.faction;

import java.util.Objects;

/** 阵营邀请（不可变），带过期时间。原插件 5 分钟过期、不能邀请自己、可指定加入后的职位。 */
public final class Invite {
  private final long id;
  private final long factionId;
  private final String inviterUuid;
  private final String invitedUuid;
  private final long rankId;
  private final long expiresAtUtc;

  public Invite(
      long id,
      long factionId,
      String inviterUuid,
      String invitedUuid,
      long rankId,
      long expiresAtUtc) {
    if (id <= 0) throw new IllegalArgumentException("id must be positive");
    if (factionId <= 0) throw new IllegalArgumentException("factionId must be positive");
    this.id = id;
    this.factionId = factionId;
    this.inviterUuid = Objects.requireNonNull(inviterUuid, "inviterUuid");
    this.invitedUuid = Objects.requireNonNull(invitedUuid, "invitedUuid");
    if (inviterUuid.equals(invitedUuid)) throw new IllegalArgumentException("不能邀请自己");
    this.rankId = rankId;
    this.expiresAtUtc = expiresAtUtc;
  }

  public boolean isExpired(long nowUtc) {
    return nowUtc >= expiresAtUtc;
  }

  public long id() {
    return id;
  }

  public long factionId() {
    return factionId;
  }

  public String inviterUuid() {
    return inviterUuid;
  }

  public String invitedUuid() {
    return invitedUuid;
  }

  public long rankId() {
    return rankId;
  }

  public long expiresAtUtc() {
    return expiresAtUtc;
  }
}
