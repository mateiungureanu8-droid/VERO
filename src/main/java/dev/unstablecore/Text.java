package dev.unstablecore;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;

/** Turns "&6Gold &cred" into a coloured, non-italic chat component. */
public final class Text {
    private Text() {}

    public static Component of(String text) {
        var out = Component.empty();
        if (text == null) return out;
        Style style = Style.EMPTY.withItalic(false);
        StringBuilder buf = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '&' && i + 1 < text.length()) {
                ChatFormatting f = ChatFormatting.getByCode(Character.toLowerCase(text.charAt(i + 1)));
                if (f != null) {
                    if (buf.length() > 0) {
                        out.append(Component.literal(buf.toString()).withStyle(style));
                        buf.setLength(0);
                    }
                    style = f == ChatFormatting.RESET ? Style.EMPTY.withItalic(false)
                            : f.isColor() ? Style.EMPTY.withItalic(false).withColor(f) : style.applyFormat(f);
                    i++;
                    continue;
                }
            }
            buf.append(c);
        }
        if (buf.length() > 0) out.append(Component.literal(buf.toString()).withStyle(style));
        return out;
    }

    public static Component msg(String text) {
        return of("&6[Unstable] &r" + text);
    }
}
