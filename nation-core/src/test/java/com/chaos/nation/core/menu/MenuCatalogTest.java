package com.chaos.nation.core.menu;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class MenuCatalogTest {

  @Test
  void categoriesAreUniqueAndNonEmpty() {
    List<MenuCategory> categories = MenuCatalog.categories();
    assertThat(categories).isNotEmpty();
    Set<String> ids = new HashSet<>();
    for (MenuCategory category : categories) {
      assertThat(ids.add(category.id())).as("重复分组 id: " + category.id()).isTrue();
      assertThat(category.entries()).isNotEmpty();
    }
  }

  @Test
  void entryIdsAreGloballyUnique() {
    Set<String> ids = new HashSet<>();
    for (MenuCategory category : MenuCatalog.categories()) {
      for (MenuEntry entry : category.entries()) {
        assertThat(ids.add(entry.id())).as("重复条目 id: " + entry.id()).isTrue();
        assertThat(entry.isCommand() || entry.isClientAction())
            .as("条目既非命令也非客户端动作: " + entry.id())
            .isTrue();
        assertThat(entry.isCommand() && entry.isClientAction())
            .as("条目同时是命令与客户端动作: " + entry.id())
            .isFalse();
      }
    }
  }

  @Test
  void findReturnsExactEntry() {
    assertThat(MenuCatalog.find("f.create")).isNotNull();
    assertThat(MenuCatalog.find("f.create").command()).isEqualTo("f create");
    assertThat(MenuCatalog.find("client.settings").clientAction()).isEqualTo("open_settings");
    assertThat(MenuCatalog.find("does.not.exist")).isNull();
    assertThat(MenuCatalog.find(null)).isNull();
  }

  @Test
  void commandTemplateUsesPlaceholders() {
    MenuEntry create = MenuCatalog.find("f.create");
    assertThat(create.commandTemplate()).isEqualTo("f create <name>");
    MenuEntry balance = MenuCatalog.find("econ.balance");
    assertThat(balance.commandTemplate()).isEqualTo("econ balance");
  }

  @Test
  void buildCommandAppendsSanitizedValues() {
    MenuEntry msg = MenuCatalog.find("chat.msg");
    assertThat(msg.buildCommand(List.of("Steve", "hello world")))
        .isEqualTo("chat msg Steve hello world");
    // 缺失参数用占位符，且值被净化。
    assertThat(msg.buildCommand(List.of("Alex"))).isEqualTo("chat msg Alex <message>");
    assertThat(msg.buildCommand(List.of("/evil\nop", "hi"))).isEqualTo("chat msg evil op hi");
  }

  @Test
  void sanitizeStripsDangerousPrefixesAndLength() {
    assertThat(MenuEntry.sanitize("  /op  ")).isEqualTo("op");
    assertThat(MenuEntry.sanitize("a\r\nb")).isEqualTo("a b");
    assertThat(MenuEntry.sanitize("x".repeat(500))).hasSize(256);
  }

  @Test
  void nonAdminHidesAdminEntries() {
    List<MenuCategory> normal = MenuCatalog.visibleTo(false);
    List<MenuCategory> admin = MenuCatalog.visibleTo(true);
    int normalCount = normal.stream().mapToInt(c -> c.entries().size()).sum();
    int adminCount = admin.stream().mapToInt(c -> c.entries().size()).sum();
    assertThat(adminCount).isGreaterThan(normalCount);
    // 普通玩家看不到 city.generate。
    assertThat(
            normal.stream()
                .flatMap(c -> c.entries().stream())
                .noneMatch(e -> e.id().equals("city.generate")))
        .isTrue();
  }

  @Test
  void argChoicesParseCorrectly() {
    MenuEntry joinmode = MenuCatalog.find("f.joinmode");
    assertThat(joinmode.args()).hasSize(1);
    assertThat(joinmode.args().get(0).isChoice()).isTrue();
    assertThat(joinmode.args().get(0).choices()).containsExactly("open", "invite");
  }

  @Test
  void catalogCoversAllMajorCommands() {
    // 确保 13 个核心玩法系统都进了菜单。
    assertThat(MenuCatalog.categories())
        .extracting(MenuCategory::id)
        .contains(
            "client",
            "faction",
            "nation",
            "economy",
            "quest",
            "siege",
            "season",
            "expedition",
            "chat",
            "progress",
            "death",
            "world",
            "system");
    assertThat(MenuCatalog.totalEntries()).isGreaterThanOrEqualTo(70);
  }
}
