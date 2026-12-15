package dev.enco.greatcombat.core.utils;

import dev.enco.greatcombat.core.config.ConfigManager;
import dev.enco.greatcombat.core.config.settings.TimeFormats;
import lombok.Setter;
import lombok.experimental.UtilityClass;

import java.time.format.DecimalStyle;

@UtilityClass
public class Time {
    @Setter
    private ConfigManager configManager;

    public String format(int sec) {
        TimeFormats secondsForms = configManager.getSecondsFormats();
        if (sec <= 0) {
            return "1 " + secondsForms.form1();
        }
        int h = sec / 3600;
        int min = (sec % 3600) / 60;
        int s = sec % 60;

        StringBuilder sb = new StringBuilder();

        TimeFormats minutesForms = configManager.getMinutesFormats();
        TimeFormats hoursForms = configManager.getHoursFormats();
        appendTimeUnit(sb, h, hoursForms.form1(), hoursForms.form3(), hoursForms.form5());
        appendTimeUnit(sb, min, minutesForms.form1(), minutesForms.form3(), minutesForms.form5());
        appendTimeUnit(sb, s, secondsForms.form1(), secondsForms.form3(), secondsForms.form5());

        return sb.toString().trim();
    }

    private void appendTimeUnit(StringBuilder sb, int value, String form1, String form3, String form5) {
        if (value > 0) {
            int start = sb.length();
            sb.append(value);
            char zeroDigit = DecimalStyle.ofDefaultLocale().getZeroDigit();
            if (zeroDigit != '0') {
                for (int i = start; i < sb.length(); i++) {
                    sb.setCharAt(i, (char) (sb.charAt(i) + zeroDigit - '0'));
                }
            }
            sb.append(' ').append(getCorrectForm(value, form1, form3, form5)).append(' ');
        }
    }

    private String getCorrectForm(int value, String form1, String form3, String form5) {
        if (configManager.isEnglish()) {
            return value == 1 ? form1 : form5;
        }
        int abs = Math.abs(value);
        int r10 = abs % 10;
        int r100 = abs % 100;

        if (r10 == 1 && r100 != 11) {
            return form1;
        } else if (r10 >= 2 && r10 <= 4 && (r100 < 10 || r100 >= 20)) {
            return form3;
        } else {
            return form5;
        }
    }
}
