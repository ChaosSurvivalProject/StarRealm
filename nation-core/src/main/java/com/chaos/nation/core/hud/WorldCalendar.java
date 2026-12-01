package com.chaos.nation.core.hud;

import java.time.LocalDate;

/**
 * 世界历法：把 Minecraft 世界天数换算为年/月/日与季节。
 *
 * <p>沿用 InfoHUD 的规则：以 {@code startYear} 年 1 月 1 日为第 1 天，按现实历法（含闰年）推进；
 * 季节按月份划分（12/1/2 冬、3/4/5 春、6/7/8 夏、9/10/11 秋）。纯 Java 可单测。</p>
 */
public final class WorldCalendar {

    /** 历法快照。 */
    public record Date(int year, int month, int day, String seasonKey, String seasonName) {
        /** yyyy-MM-dd，年份至少 4 位。 */
        public String isoDate() {
            String y = year < 0 ? "-" + String.format("%04d", -year) : String.format("%04d", year);
            return y + "-" + String.format("%02d", month) + "-" + String.format("%02d", day);
        }
    }

    public static final String[] SEASON_NAMES = {"冬季", "春季", "夏季", "秋季"};

    private final int startYear;

    public WorldCalendar(int startYear) {
        if (startYear < -999_999_999 || startYear > 999_999_999) {
            throw new IllegalArgumentException("起始年份越界");
        }
        this.startYear = startYear;
    }

    public WorldCalendar() { this(1); }

    /** 解析世界天数（从 1 起）。异常回退到起始年 1 月 1 日。 */
    public Date resolve(long worldDay) {
        long day = Math.max(1L, worldDay);
        LocalDate date;
        try {
            date = LocalDate.of(startYear, 1, 1).plusDays(day - 1);
        } catch (RuntimeException ex) {
            date = LocalDate.of(startYear, 1, 1);
        }
        int month = date.getMonthValue();
        int seasonIndex = switch (month) {
            case 12, 1, 2 -> 0;
            case 3, 4, 5 -> 1;
            case 6, 7, 8 -> 2;
            default -> 3;
        };
        String key = switch (seasonIndex) {
            case 0 -> "winter";
            case 1 -> "spring";
            case 2 -> "summer";
            default -> "autumn";
        };
        return new Date(date.getYear(), month, date.getDayOfMonth(), key, SEASON_NAMES[seasonIndex]);
    }
}
