package com.chaos.nation.core.death;

/** 三种卷轴：护身（被动免掉落）、回城（传送到床）、回溯（传送到死亡点）。 */
public enum ScrollKind {
  PROTECT("protect", "护身卷轴"),
  TOWN("town", "回城卷轴"),
  RECALL("recall", "回溯卷轴");

  private final String id;
  private final String displayName;

  ScrollKind(String id, String displayName) {
    this.id = id;
    this.displayName = displayName;
  }

  public String id() {
    return id;
  }

  public String displayName() {
    return displayName;
  }

  public static ScrollKind fromId(String s) {
    if (s == null) return null;
    for (ScrollKind k : values()) {
      if (k.id.equalsIgnoreCase(s.trim())) return k;
    }
    return null;
  }
}
