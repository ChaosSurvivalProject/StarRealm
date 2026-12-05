package com.chaos.nation.store;

import com.chaos.nation.core.whale.WhaleMemory;
import com.chaos.nation.core.whale.WhalePetState;
import com.chaos.nation.core.whale.WhaleRedeemCode;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import javax.sql.DataSource;

/**
 * 鲸鲸跨服仓储：对应 V4__whale.sql。
 *
 * <p>三端共享同一个 MySQL，按 player_uuid 读写鲸鲸关系/兑换码/记忆，实现跨服宠物不丢失。 所有 SQL
 * 参数化（防注入），写操作在单事务内完成。数据库不可用时由调用方降级为内存态，不阻断游戏。
 */
public final class JdbcWhaleRepository {
  private static final String SELECT_PET =
      "SELECT player_uuid,player_name,owned,affection,bonded_at_utc,last_feed_utc,"
          + "last_speak_utc,chat_count_today,chat_day_utc,version FROM whale_pet WHERE player_uuid=?";
  private static final String UPSERT_PET =
      "INSERT INTO whale_pet (player_uuid,player_name,owned,affection,bonded_at_utc,last_feed_utc,"
          + "last_speak_utc,chat_count_today,chat_day_utc,version,updated_at_utc) "
          + "VALUES (?,?,?,?,?,?,?,?,?,?,?) ON DUPLICATE KEY UPDATE "
          + "player_name=VALUES(player_name),owned=VALUES(owned),affection=VALUES(affection),"
          + "bonded_at_utc=VALUES(bonded_at_utc),last_feed_utc=VALUES(last_feed_utc),"
          + "last_speak_utc=VALUES(last_speak_utc),chat_count_today=VALUES(chat_count_today),"
          + "chat_day_utc=VALUES(chat_day_utc),version=VALUES(version),updated_at_utc=VALUES(updated_at_utc)";

  private static final String SELECT_CODE =
      "SELECT code,created_at_utc,expires_at_utc,used_by FROM whale_redeem_code WHERE code=?";
  private static final String INSERT_CODE =
      "INSERT IGNORE INTO whale_redeem_code (code,created_at_utc,expires_at_utc,used_by) VALUES (?,?,?,NULL)";
  private static final String CLAIM_CODE =
      "UPDATE whale_redeem_code SET used_by=? , used_at_utc=? "
          + "WHERE code=? AND used_by IS NULL AND expires_at_utc>=?";

  private static final String INSERT_MEMORY =
      "INSERT INTO whale_memory (player_uuid,text,affection_delta,at_utc) VALUES (?,?,?,?)";
  private static final String SELECT_MEMORY =
      "SELECT player_uuid,text,affection_delta,at_utc FROM whale_memory WHERE player_uuid=? "
          + "ORDER BY at_utc DESC LIMIT ?";

  private final DataSource dataSource;

  public JdbcWhaleRepository(DataSource dataSource) {
    this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
  }

  /** 读取玩家鲸鲸关系；不存在返回 null。 */
  public WhalePetState loadPet(String playerUuid) {
    try (Connection c = dataSource.getConnection();
        PreparedStatement ps = c.prepareStatement(SELECT_PET)) {
      ps.setString(1, playerUuid);
      try (ResultSet rs = ps.executeQuery()) {
        if (!rs.next()) return null;
        return new WhalePetState(
            rs.getString(1),
            rs.getString(2),
            rs.getBoolean(3),
            rs.getInt(4),
            rs.getLong(5),
            rs.getLong(6),
            rs.getLong(7),
            rs.getInt(8),
            rs.getLong(9),
            rs.getLong(10));
      }
    } catch (SQLException e) {
      throw new IllegalStateException("读取鲸鲸关系失败", e);
    }
  }

  /** 保存（upsert）玩家鲸鲸关系，单语句原子写。 */
  public void savePet(WhalePetState state, long nowUtc) {
    try (Connection c = dataSource.getConnection();
        PreparedStatement ps = c.prepareStatement(UPSERT_PET)) {
      ps.setString(1, state.playerUuid());
      ps.setString(2, state.playerName());
      ps.setBoolean(3, state.owned());
      ps.setInt(4, state.affection());
      ps.setLong(5, state.bondedAtUtc());
      ps.setLong(6, state.lastFeedUtc());
      ps.setLong(7, state.lastSpeakUtc());
      ps.setInt(8, state.chatCountToday());
      ps.setLong(9, state.chatDayUtc());
      ps.setLong(10, state.version());
      ps.setLong(11, nowUtc);
      ps.executeUpdate();
    } catch (SQLException e) {
      throw new IllegalStateException("保存鲸鲸关系失败", e);
    }
  }

  /** 写入兑换码（VC 生成时跨服共享）。 */
  public void insertCode(WhaleRedeemCode code) {
    try (Connection c = dataSource.getConnection();
        PreparedStatement ps = c.prepareStatement(INSERT_CODE)) {
      ps.setString(1, code.code());
      ps.setLong(2, code.createdAtUtc());
      ps.setLong(3, code.expiresAtUtc());
      ps.executeUpdate();
    } catch (SQLException e) {
      throw new IllegalStateException("写入兑换码失败", e);
    }
  }

  /** 读取兑换码；不存在返回 null。 */
  public WhaleRedeemCode loadCode(String code) {
    try (Connection c = dataSource.getConnection();
        PreparedStatement ps = c.prepareStatement(SELECT_CODE)) {
      ps.setString(1, code);
      try (ResultSet rs = ps.executeQuery()) {
        if (!rs.next()) return null;
        String used = rs.getString(4);
        return new WhaleRedeemCode(rs.getString(1), rs.getLong(2), rs.getLong(3), used);
      }
    } catch (SQLException e) {
      throw new IllegalStateException("读取兑换码失败", e);
    }
  }

  /** 原子核销兑换码：仅当未使用且未过期时更新 used_by，返回是否核销成功。 条件更新保证并发下只有一个玩家能核销成功（一次性）。 */
  public boolean claimCode(String code, String playerUuid, long nowUtc) {
    try (Connection c = dataSource.getConnection();
        PreparedStatement ps = c.prepareStatement(CLAIM_CODE)) {
      ps.setString(1, playerUuid);
      ps.setLong(2, nowUtc);
      ps.setString(3, code);
      ps.setLong(4, nowUtc);
      return ps.executeUpdate() == 1;
    } catch (SQLException e) {
      throw new IllegalStateException("核销兑换码失败", e);
    }
  }

  /** 写入一条对话记忆。 */
  public void insertMemory(WhaleMemory memory) {
    try (Connection c = dataSource.getConnection();
        PreparedStatement ps = c.prepareStatement(INSERT_MEMORY)) {
      ps.setString(1, memory.playerUuid());
      ps.setString(2, memory.text());
      ps.setInt(3, memory.affectionDelta());
      ps.setLong(4, memory.atUtc());
      ps.executeUpdate();
    } catch (SQLException e) {
      throw new IllegalStateException("写入鲸鲸记忆失败", e);
    }
  }

  /** 读取玩家最近 N 条记忆（按时间倒序）。 */
  public List<WhaleMemory> loadMemories(String playerUuid, int limit) {
    List<WhaleMemory> out = new ArrayList<>();
    try (Connection c = dataSource.getConnection();
        PreparedStatement ps = c.prepareStatement(SELECT_MEMORY)) {
      ps.setString(1, playerUuid);
      ps.setInt(2, Math.max(1, Math.min(100, limit)));
      try (ResultSet rs = ps.executeQuery()) {
        while (rs.next()) {
          out.add(new WhaleMemory(rs.getString(1), rs.getString(2), rs.getLong(4), rs.getInt(3)));
        }
      }
      return out;
    } catch (SQLException e) {
      throw new IllegalStateException("读取鲸鲸记忆失败", e);
    }
  }
}
