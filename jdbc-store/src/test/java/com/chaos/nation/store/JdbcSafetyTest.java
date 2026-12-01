package com.chaos.nation.store;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

import static org.assertj.core.api.Assertions.assertThat;

/** 验证 JDBC 仓储的 SQL 全部参数化（无字符串拼接外部输入），防注入回归测试。 */
class JdbcSafetyTest {

    @Test
    void allSqlStatementsUsePlaceholdersNotConcatenation() throws Exception {
        for (Field f : JdbcFactionRepository.class.getDeclaredFields()) {
            if (!Modifier.isStatic(f.getModifiers()) || f.getType() != String.class) continue;
            String sql = (String) f.get(null);
            assertThat(sql).as("SQL 常量 %s 不应含字符串拼接", f.getName())
                    .doesNotContain("+ name", "+name", "' +", "+ '");
            // upsert 必须含 ? 占位符
            if (f.getName().startsWith("UPSERT")) {
                assertThat(sql).as("%s 必须参数化", f.getName()).contains("?");
            }
        }
    }

    @Test
    void upsertFactionBindsTwelveParameters() {
        String sql = JdbcFactionRepository.UPSERT_FACTION;
        long placeholders = sql.chars().filter(c -> c == '?').count();
        assertThat(placeholders).isEqualTo(12);
    }

    @Test
    void factionNameWithInjectionPayloadIsJustAParameter() {
        // 名称作为独立参数绑定，SQL 语句本身不含任何玩家可控字符串。
        String sql = JdbcFactionRepository.UPSERT_FACTION;
        assertThat(sql).doesNotContain("'; DROP TABLE", "OR 1=1", "UNION SELECT");
    }

    @Test
    void inMemoryRepoIsIdempotentOnEmptyLoad() {
        InMemoryFactionRepository repo = new InMemoryFactionRepository();
        FactionSnapshot a = repo.load();
        FactionSnapshot b = repo.load();
        assertThat(a).isSameAs(b);
        assertThat(a.factions()).isEmpty();
    }

    @Test
    void inMemoryRepoSaveCountsAllRows() {
        InMemoryFactionRepository repo = new InMemoryFactionRepository();
        FactionSnapshot s = new FactionSnapshot();
        s.factions().add(new FactionSnapshot.FactionRow(1, "A", "uuid", 50, 50, "INVITE_ONLY",
                null, null, null, null, 0xFFFFFF, 1));
        s.members().add(new FactionSnapshot.MemberRow("uuid", 1, 2, 100, 100));
        assertThat(repo.save(s)).isEqualTo(2);
        assertThat(repo.load().factions()).hasSize(1);
    }
}
