package com.chaos.nation.core.death;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * 死亡文案池：按分类维护文案列表，支持 random / cycle 两种选文策略（纯 Java，可注入随机源便于测试）。
 *
 * <p>相比原插件的修复：
 *
 * <ul>
 *   <li>分类 key 统一大小写归一，避免配置大小写不一致导致选不到文案；
 *   <li>空文案列表不会返回 null 造成播报中断，回退到 default 再回退到内置兜底文案；
 *   <li>cycle 游标按分类独立维护，重启后可恢复。
 * </ul>
 */
public final class TemplatePool {
  public enum SelectionMode {
    RANDOM,
    CYCLE
  }

  private static final String FALLBACK = "<gray>{player} 倒下了</gray>";

  private final Map<String, List<String>> pools = new HashMap<>();
  private final Map<String, Integer> cursors = new HashMap<>();
  private final SelectionMode mode;
  private final Random random;

  public TemplatePool(Map<String, List<String>> templates, SelectionMode mode, Random random) {
    this.mode = mode == null ? SelectionMode.RANDOM : mode;
    this.random = random == null ? new Random() : random;
    if (templates != null) {
      templates.forEach(
          (key, list) -> {
            if (key == null || list == null) return;
            List<String> copy =
                new ArrayList<>(
                    list.stream().filter(s -> s != null && !s.isBlank()).toList());
            if (!copy.isEmpty()) pools.put(normalize(key), List.copyOf(copy));
          });
    }
  }

  public boolean has(String category) {
    return category != null && pools.containsKey(normalize(category));
  }

  /** 导出全部已配置分类 key（供死因解析器判断自定义怪物/中文分类）。 */
  public java.util.Set<String> categories() {
    return java.util.Set.copyOf(pools.keySet());
  }

  /** 选一条文案。优先目标分类，其次 default，最后内置兜底。 */
  public String pick(String category) {
    String key = category == null ? "" : normalize(category);
    if (!pools.containsKey(key)) key = "default";
    List<String> list = pools.get(key);
    if (list == null || list.isEmpty()) return FALLBACK;
    if (mode == SelectionMode.CYCLE) {
      int i = cursors.getOrDefault(key, 0) % list.size();
      cursors.put(key, i + 1);
      return list.get(i);
    }
    return list.get(random.nextInt(list.size()));
  }

  /** 导出 cycle 游标，供配置热重载后保留轮询进度。 */
  public Map<String, Integer> exportCursors() {
    return Map.copyOf(cursors);
  }

  public void restoreCursors(Map<String, Integer> saved) {
    cursors.clear();
    if (saved != null) cursors.putAll(saved);
  }

  private static String normalize(String s) {
    return s.trim().toLowerCase(Locale.ROOT);
  }
}
