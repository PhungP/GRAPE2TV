package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Calendar;
import java.util.Locale;

public class MonthCalendarViewTest {
    private static String week(Locale locale) {
        StringBuilder b = new StringBuilder();
        for (int d = Calendar.SUNDAY; d <= Calendar.SATURDAY; d++) {
            b.append(MonthCalendarView.weekdayLabel(locale, d)).append(' ');
        }
        return b.toString().trim();
    }

    @Test
    public void englishColumnsNameTheirOwnDay() {
        assertEquals("Su Mo Tu We Th Fr Sa", week(Locale.US));
    }

    @Test
    public void vietnameseLabels() {
        assertEquals("CN T2 T3 T4 T5 T6 T7", week(new Locale("vi", "VN")));
    }
}
