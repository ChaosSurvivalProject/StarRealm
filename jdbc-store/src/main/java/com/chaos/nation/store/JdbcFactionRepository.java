package com.chaos.nation.store;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Objects;

/**
 * MySQL 阵营仓储：对应 V3__factions.sql，全量加载/保存阵营状态。
 *
 * <p>安全约定：
 * <ul>
 *   <li>所有 SQL 使用 {@code ?} 参数绑定，绝不把阵营名称等外部输入拼进语句（修复原 ImprovedFactions 的注入隐患）。</li>
 *   <li>save 在单事务内执行，失败整体回滚，避免半写入状态。</li>
 * </ul>
 */
public final class JdbcFactionRepository implements FactionSnapshotRepository {
    // 集中声明 SQL，便于审计"无字符串拼接"。
    static final String SELECT_FACTIONS =
            "SELECT faction_id,name,owner_uuid,max_power,power,join_type,icon_base64,home_world,"
                    + "home_chunk_x,home_chunk_z,color_rgb,version FROM factions";
    static final String SELECT_MEMBERS =
            "SELECT player_uuid,faction_id,rank_id,joined_at_utc,last_active_utc FROM faction_members";
    static final String SELECT_RANKS =
            "SELECT rank_id,faction_id,name,priority,is_default FROM faction_ranks";
    static final String SELECT_PERMS =
            "SELECT rank_id,permission,allowed FROM faction_rank_permissions";
    static final String SELECT_INVITES =
            "SELECT invite_id,faction_id,inviter_uuid,invited_uuid,rank_id,expires_at_utc FROM faction_invites";
    static final String SELECT_BANS =
            "SELECT faction_id,player_uuid,banned_at_utc FROM faction_bans";
    static final String SELECT_RELATIONS =
            "SELECT faction_a,faction_b,relation,version FROM faction_relations";
    static final String SELECT_CLAIMS =
            "SELECT chunk_x,chunk_z,nation_id FROM territory_claims WHERE nation_id > 0";

    static final String UPSERT_FACTION =
            "INSERT INTO factions (faction_id,name,owner_uuid,max_power,power,join_type,icon_base64,"
                    + "home_world,home_chunk_x,home_chunk_z,color_rgb,version) VALUES (?,?,?,?,?,?,?,?,?,?,?,?) "
                    + "ON DUPLICATE KEY UPDATE name=VALUES(name),owner_uuid=VALUES(owner_uuid),"
                    + "max_power=VALUES(max_power),power=VALUES(power),join_type=VALUES(join_type),"
                    + "icon_base64=VALUES(icon_base64),home_world=VALUES(home_world),"
                    + "home_chunk_x=VALUES(home_chunk_x),home_chunk_z=VALUES(home_chunk_z),"
                    + "color_rgb=VALUES(color_rgb),version=VALUES(version)";
    static final String UPSERT_MEMBER =
            "INSERT INTO faction_members (player_uuid,faction_id,rank_id,joined_at_utc,last_active_utc) "
                    + "VALUES (?,?,?,?,?) ON DUPLICATE KEY UPDATE rank_id=VALUES(rank_id),"
                    + "last_active_utc=VALUES(last_active_utc)";
    static final String UPSERT_RANK =
            "INSERT INTO faction_ranks (rank_id,faction_id,name,priority,is_default) VALUES (?,?,?,?,?) "
                    + "ON DUPLICATE KEY UPDATE name=VALUES(name),priority=VALUES(priority),is_default=VALUES(is_default)";
    static final String UPSERT_PERM =
            "INSERT INTO faction_rank_permissions (rank_id,permission,allowed) VALUES (?,?,?) "
                    + "ON DUPLICATE KEY UPDATE allowed=VALUES(allowed)";
    static final String UPSERT_INVITE =
            "INSERT INTO faction_invites (invite_id,faction_id,inviter_uuid,invited_uuid,rank_id,expires_at_utc) "
                    + "VALUES (?,?,?,?,?,?) ON DUPLICATE KEY UPDATE expires_at_utc=VALUES(expires_at_utc)";
    static final String UPSERT_BAN =
            "INSERT INTO faction_bans (faction_id,player_uuid,banned_at_utc) VALUES (?,?,?) "
                    + "ON DUPLICATE KEY UPDATE banned_at_utc=VALUES(banned_at_utc)";
    static final String UPSERT_RELATION =
            "INSERT INTO faction_relations (faction_a,faction_b,relation,version) VALUES (?,?,?,?) "
                    + "ON DUPLICATE KEY UPDATE relation=VALUES(relation),version=VALUES(version)";
    static final String UPSERT_CLAIM =
            "INSERT INTO territory_claims (chunk_x,chunk_z,nation_id) VALUES (?,?,?) "
                    + "ON DUPLICATE KEY UPDATE nation_id=VALUES(nation_id)";

    private final DataSource dataSource;

    public JdbcFactionRepository(DataSource dataSource) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
    }

    @Override
    public FactionSnapshot load() {
        FactionSnapshot snap = new FactionSnapshot();
        try (Connection c = dataSource.getConnection()) {
            try (PreparedStatement ps = c.prepareStatement(SELECT_FACTIONS);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    snap.factions().add(new FactionSnapshot.FactionRow(
                            rs.getLong(1), rs.getString(2), rs.getString(3), rs.getInt(4), rs.getInt(5),
                            rs.getString(6), rs.getString(7), rs.getString(8),
                            (Integer) rs.getObject(9), (Integer) rs.getObject(10),
                            rs.getInt(11), rs.getLong(12)));
                }
            }
            try (PreparedStatement ps = c.prepareStatement(SELECT_MEMBERS);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    snap.members().add(new FactionSnapshot.MemberRow(
                            rs.getString(1), rs.getLong(2), rs.getLong(3), rs.getLong(4), rs.getLong(5)));
                }
            }
            try (PreparedStatement ps = c.prepareStatement(SELECT_RANKS);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    snap.ranks().add(new FactionSnapshot.RankRow(
                            rs.getLong(1), rs.getLong(2), rs.getString(3), rs.getInt(4), rs.getBoolean(5)));
                }
            }
            try (PreparedStatement ps = c.prepareStatement(SELECT_PERMS);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    snap.permissions().add(new FactionSnapshot.PermRow(
                            rs.getLong(1), rs.getString(2), rs.getBoolean(3)));
                }
            }
            try (PreparedStatement ps = c.prepareStatement(SELECT_INVITES);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    snap.invites().add(new FactionSnapshot.InviteRow(
                            rs.getLong(1), rs.getLong(2), rs.getString(3), rs.getString(4),
                            rs.getLong(5), rs.getLong(6)));
                }
            }
            try (PreparedStatement ps = c.prepareStatement(SELECT_BANS);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    snap.bans().add(new FactionSnapshot.BanRow(rs.getLong(1), rs.getString(2), rs.getLong(3)));
                }
            }
            try (PreparedStatement ps = c.prepareStatement(SELECT_RELATIONS);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    snap.relations().add(new FactionSnapshot.RelationRow(
                            rs.getLong(1), rs.getLong(2), rs.getString(3), rs.getLong(4)));
                }
            }
            try (PreparedStatement ps = c.prepareStatement(SELECT_CLAIMS);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    snap.claims().add(new FactionSnapshot.ClaimRow(rs.getInt(1), rs.getInt(2), rs.getLong(3)));
                }
            }
            // nextId 取所有已用 ID 的最大值 + 1，保证恢复后不与历史 ID 冲突。
            long maxId = 0;
            for (FactionSnapshot.FactionRow f : snap.factions()) maxId = Math.max(maxId, f.id());
            for (FactionSnapshot.RankRow r : snap.ranks()) maxId = Math.max(maxId, r.rankId());
            for (FactionSnapshot.InviteRow i : snap.invites()) maxId = Math.max(maxId, i.id());
            snap.nextId(maxId + 1);
            snap.capturedAtUtc(System.currentTimeMillis());
            return snap;
        } catch (SQLException e) {
            throw new IllegalStateException("加载阵营快照失败", e);
        }
    }

    @Override
    public int save(FactionSnapshot snap) {
        Objects.requireNonNull(snap, "snapshot");
        int written = 0;
        try (Connection c = dataSource.getConnection()) {
            boolean oldAutoCommit = c.getAutoCommit();
            c.setAutoCommit(false);
            try {
                try (PreparedStatement ps = c.prepareStatement(UPSERT_FACTION)) {
                    for (FactionSnapshot.FactionRow f : snap.factions()) {
                        ps.setLong(1, f.id()); ps.setString(2, f.name()); ps.setString(3, f.ownerUuid());
                        ps.setInt(4, f.maxPower()); ps.setInt(5, f.power()); ps.setString(6, f.joinType());
                        ps.setString(7, f.iconBase64()); ps.setString(8, f.homeWorld());
                        ps.setObject(9, f.homeChunkX()); ps.setObject(10, f.homeChunkZ());
                        ps.setInt(11, f.colorRgb()); ps.setLong(12, f.version());
                        ps.addBatch(); written++;
                    }
                    ps.executeBatch();
                }
                try (PreparedStatement ps = c.prepareStatement(UPSERT_RANK)) {
                    for (FactionSnapshot.RankRow r : snap.ranks()) {
                        ps.setLong(1, r.rankId()); ps.setLong(2, r.factionId()); ps.setString(3, r.name());
                        ps.setInt(4, r.priority()); ps.setBoolean(5, r.isDefault());
                        ps.addBatch(); written++;
                    }
                    ps.executeBatch();
                }
                try (PreparedStatement ps = c.prepareStatement(UPSERT_PERM)) {
                    for (FactionSnapshot.PermRow p : snap.permissions()) {
                        ps.setLong(1, p.rankId()); ps.setString(2, p.permission()); ps.setBoolean(3, p.allowed());
                        ps.addBatch(); written++;
                    }
                    ps.executeBatch();
                }
                try (PreparedStatement ps = c.prepareStatement(UPSERT_MEMBER)) {
                    for (FactionSnapshot.MemberRow m : snap.members()) {
                        ps.setString(1, m.uuid()); ps.setLong(2, m.factionId()); ps.setLong(3, m.rankId());
                        ps.setLong(4, m.joinedAtUtc()); ps.setLong(5, m.lastActiveUtc());
                        ps.addBatch(); written++;
                    }
                    ps.executeBatch();
                }
                try (PreparedStatement ps = c.prepareStatement(UPSERT_INVITE)) {
                    for (FactionSnapshot.InviteRow i : snap.invites()) {
                        ps.setLong(1, i.id()); ps.setLong(2, i.factionId()); ps.setString(3, i.inviterUuid());
                        ps.setString(4, i.invitedUuid()); ps.setLong(5, i.rankId());
                        ps.setLong(6, i.expiresAtUtc());
                        ps.addBatch(); written++;
                    }
                    ps.executeBatch();
                }
                try (PreparedStatement ps = c.prepareStatement(UPSERT_BAN)) {
                    for (FactionSnapshot.BanRow b : snap.bans()) {
                        ps.setLong(1, b.factionId()); ps.setString(2, b.playerUuid());
                        ps.setLong(3, b.bannedAtUtc());
                        ps.addBatch(); written++;
                    }
                    ps.executeBatch();
                }
                try (PreparedStatement ps = c.prepareStatement(UPSERT_RELATION)) {
                    for (FactionSnapshot.RelationRow r : snap.relations()) {
                        ps.setLong(1, r.factionA()); ps.setLong(2, r.factionB());
                        ps.setString(3, r.relation()); ps.setLong(4, r.version());
                        ps.addBatch(); written++;
                    }
                    ps.executeBatch();
                }
                try (PreparedStatement ps = c.prepareStatement(UPSERT_CLAIM)) {
                    for (FactionSnapshot.ClaimRow cl : snap.claims()) {
                        ps.setInt(1, cl.chunkX()); ps.setInt(2, cl.chunkZ()); ps.setLong(3, cl.factionId());
                        ps.addBatch(); written++;
                    }
                    ps.executeBatch();
                }
                c.commit();
            } catch (SQLException e) {
                c.rollback();
                throw new IllegalStateException("保存阵营快照失败，已回滚", e);
            } finally {
                c.setAutoCommit(oldAutoCommit);
            }
            return written;
        } catch (SQLException e) {
            throw new IllegalStateException("数据库访问失败", e);
        }
    }
}
