package com.chaos.nation.plugin.menu;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class MenuChatViewTest {
  private final MenuChatView view = new MenuChatView();

  @Test
  void homeListsAllCategoriesAsClickable() {
    List<MenuChatView.Line> lines = view.home(false);
    assertThat(lines).isNotEmpty();
    long clickable = lines.stream().filter(MenuChatView.Line::clickable).count();
    assertThat(clickable).isGreaterThanOrEqualTo(12);
    assertThat(lines.stream().anyMatch(l -> l.value().equals("/menu open faction"))).isTrue();
  }

  @Test
  void categoryRowsAreClickable() {
    List<MenuChatView.Line> lines = view.category("faction", false);
    assertThat(lines.stream().anyMatch(l -> l.value().equals("/f list"))).isTrue();
    // 需输入参数的命令用 suggestCommand 预填模板。
    assertThat(
            lines.stream()
                .anyMatch(l ->
                    l.kind() == MenuChatView.ClickKind.SUGGEST
                        && l.value().equals("/f create <name>")))
        .isTrue();
    assertThat(lines.stream().anyMatch(l -> l.value().equals("/menu"))).isTrue();
  }

  @Test
  void adminSeesAdminCommands() {
    List<MenuChatView.Line> normal = view.category("world", false);
    List<MenuChatView.Line> admin = view.category("world", true);
    assertThat(normal.stream().noneMatch(l -> l.value().equals("/city generate"))).isTrue();
    assertThat(admin.stream().anyMatch(l -> l.value().equals("/city generate"))).isTrue();
  }

  @Test
  void clientActionLineGuidesToMenuKey() {
    List<MenuChatView.Line> lines = view.category("client", false);
    assertThat(lines.stream().anyMatch(l -> l.text().contains("N"))).isTrue();
  }

  @Test
  void unknownCategoryReturnsHint() {
    List<MenuChatView.Line> lines = view.category("not_exist", false);
    assertThat(lines).hasSize(1);
    assertThat(lines.get(0).clickable()).isFalse();
  }
}
