package com.chaos.nation.core.worldgen;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 完整生成计划：城市选址 + 道路网络。纯数据，服务端据此投影到世界。 */
public final class CityLayout {
  private final WorldGenConfig config;
  private final List<CitySite> cities;
  private final List<RoadSegment> roads;

  public CityLayout(WorldGenConfig config, List<CitySite> cities, List<RoadSegment> roads) {
    this.config = config;
    this.cities = Collections.unmodifiableList(new ArrayList<>(cities));
    this.roads = Collections.unmodifiableList(new ArrayList<>(roads));
  }

  public WorldGenConfig config() {
    return config;
  }

  public List<CitySite> cities() {
    return cities;
  }

  public List<RoadSegment> roads() {
    return roads;
  }

  /** 城市数量。 */
  public int size() {
    return cities.size();
  }

  /** 稳定摘要，便于日志与命令展示。 */
  public String summary() {
    return "城市=" + cities.size() + " 道路=" + roads.size() + " 种子=" + config.seed();
  }
}
