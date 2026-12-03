package com.chaos.nation.core.menu;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class MenuQueryTest {

  @Test
  void searchByLabelAndId() {
    List<MenuEntry> byLabel = MenuQuery.search("阵营", false);
    assertThat(byLabel).isNotEmpty();
    assertThat(byLabel).anyMatch(e -> e.id().equals("f.create"));

    List<MenuEntry> byId = MenuQuery.search("f.create", false);
    assertThat(byId).anyMatch(e -> e.id().equals("f.create"));
  }

  @Test
  void searchCaseInsensitiveAndBlank() {
    assertThat(MenuQuery.search("F.CREATE", false)).anyMatch(e -> e.id().equals("f.create"));
    assertThat(MenuQuery.search("", false)).isEmpty();
    assertThat(MenuQuery.search("  ", false)).isEmpty();
    assertThat(MenuQuery.search(null, false)).isEmpty();
  }

  @Test
  void searchHidesAdminForNormalPlayer() {
    List<MenuEntry> normal = MenuQuery.search("city.generate", false);
    assertThat(normal).noneMatch(e -> e.id().equals("city.generate"));
    List<MenuEntry> admin = MenuQuery.search("city.generate", true);
    assertThat(admin).anyMatch(e -> e.id().equals("city.generate"));
  }

  @Test
  void favoritesRespectsValidityAndPermission() {
    List<MenuEntry> fav =
        MenuQuery.favorites(List.of("f.create", "ghost.entry", "city.generate"), true);
    assertThat(fav)
        .hasSize(2)
        .extracting(MenuEntry::id)
        .containsExactly("f.create", "city.generate");
    List<MenuEntry> favNormal = MenuQuery.favorites(List.of("f.create", "city.generate"), false);
    assertThat(favNormal).hasSize(1).extracting(MenuEntry::id).containsExactly("f.create");
    assertThat(MenuQuery.favorites(List.of(), false)).isEmpty();
  }
}
