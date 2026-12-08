package com.chaos.nation.core.season;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/** v3.8.1：六类积分权重化（按服务器类型）与赛季末保留成就分。 */
class SeasonWeightTest {

  @Test
  void pvpPresetWeightsSiege() {
    SeasonService s = new SeasonService(() -> 0L, 1000L, 0L);
    s.addScore("p", SeasonService.ScoreSource.SIEGE, 100);
    s.addScore("p", SeasonService.ScoreSource.ECONOMY, 100);
    s.applyPreset(SeasonService.Preset.PVP);
    assertEquals(2.0, s.weight(SeasonService.ScoreSource.SIEGE));
    assertEquals(0.5, s.weight(SeasonService.ScoreSource.ECONOMY));
    assertEquals(250L, s.totalScore("p"), "SIEGE 100×2 + ECONOMY 100×0.5 = 250");
  }

  @Test
  void buildPresetWeightsTerritoryAndExpedition() {
    SeasonService s = new SeasonService(() -> 0L, 1000L, 0L);
    s.addScore("p", SeasonService.ScoreSource.TERRITORY, 100);
    s.addScore("p", SeasonService.ScoreSource.EXPEDITION, 100);
    s.applyPreset(SeasonService.Preset.BUILD);
    assertEquals(350L, s.totalScore("p"), "TERRITORY 100×2 + EXPEDITION 100×1.5 = 350");
  }

  @Test
  void keepAchievementPointsAcrossSeasons() {
    SeasonService s = new SeasonService(() -> 0L, 1000L, 0L);
    s.addScore("p", SeasonService.ScoreSource.ACHIEVEMENT, 500);
    s.addScore("p", SeasonService.ScoreSource.SIEGE, 300);
    s.setKeepAchievementPoints(true);

    var settled = s.settleIfNeeded();
    assertEquals(1, settled.size());
    assertEquals(500L, s.rawScore("p", SeasonService.ScoreSource.ACHIEVEMENT), "成就分保留");
    assertEquals(0L, s.rawScore("p", SeasonService.ScoreSource.SIEGE), "其它积分清零");
  }

  @Test
  void defaultClearsEverything() {
    SeasonService s = new SeasonService(() -> 0L, 1000L, 0L);
    s.addScore("p", SeasonService.ScoreSource.ACHIEVEMENT, 500);
    s.settleIfNeeded();
    assertEquals(0L, s.rawScore("p", SeasonService.ScoreSource.ACHIEVEMENT));
  }
}
