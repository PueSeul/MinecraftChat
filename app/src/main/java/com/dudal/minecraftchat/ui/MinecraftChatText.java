package com.dudal.minecraftchat.ui;

import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StrikethroughSpan;
import android.text.style.StyleSpan;
import android.text.style.UnderlineSpan;

import com.dudal.minecraftchat.protocol.LegacyText;

public final class MinecraftChatText {
    private static final int MUTED_NEUTRAL = 0x7f8c82;
    private static final int SOURCE_WEIGHT = 45;

    private MinecraftChatText() {}

    public static CharSequence format(String rawText, int fallbackColor) {
        LegacyText.Parsed parsed = LegacyText.parse(rawText);
        if (!parsed.hadFormatting()) {
            return parsed.getPlainText();
        }

        SpannableStringBuilder result = new SpannableStringBuilder();
        for (LegacyText.Run run : parsed.getRuns()) {
            int start = result.length();
            result.append(run.getText());
            int end = result.length();
            int color = run.getColor() == null
                    ? fallbackColor : mutedColor(run.getColor());
            result.setSpan(new ForegroundColorSpan(color), start, end,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            if (run.isBold() || run.isItalic()) {
                int style = run.isBold() && run.isItalic()
                        ? Typeface.BOLD_ITALIC
                        : run.isBold() ? Typeface.BOLD : Typeface.ITALIC;
                result.setSpan(new StyleSpan(style), start, end,
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            if (run.isUnderlined()) {
                result.setSpan(new UnderlineSpan(), start, end,
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            if (run.isStrikethrough()) {
                result.setSpan(new StrikethroughSpan(), start, end,
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        return result;
    }

    static int mutedColor(int rgb) {
        int red = blend((rgb >>> 16) & 0xff, (MUTED_NEUTRAL >>> 16) & 0xff);
        int green = blend((rgb >>> 8) & 0xff, (MUTED_NEUTRAL >>> 8) & 0xff);
        int blue = blend(rgb & 0xff, MUTED_NEUTRAL & 0xff);
        return 0xff000000 | red << 16 | green << 8 | blue;
    }

    private static int blend(int source, int neutral) {
        return (source * SOURCE_WEIGHT + neutral * (100 - SOURCE_WEIGHT) + 50) / 100;
    }
}
