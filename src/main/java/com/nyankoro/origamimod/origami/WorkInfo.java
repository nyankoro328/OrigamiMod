package com.nyankoro.origamimod.origami;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.FriendlyByteBuf;

import java.net.URI;

// 画像を再利用する場合も作品情報はアイテムごとに保持する。
public record WorkInfo(String title, String author, String link) {
    public static final WorkInfo EMPTY = new WorkInfo("", "", "");
    public static final Codec<WorkInfo> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.optionalFieldOf("title", "").forGetter(WorkInfo::title),
            Codec.STRING.optionalFieldOf("author", "").forGetter(WorkInfo::author),
            Codec.STRING.optionalFieldOf("link", "").forGetter(WorkInfo::link)
    ).apply(i, WorkInfo::new));

    public WorkInfo {
        title = clean(title, 128);
        author = clean(author, 64);
        link = safeLink(link);
    }

    private static String clean(String value, int limit) {
        if (value == null || value.length() > limit) return "";
        return value.replaceAll("[\\p{Cc}\\p{Cf}§]", "").strip();
    }

    private static String safeLink(String value) {
        if (value == null || value.isBlank() || value.length() > 256
                || !value.matches("[!-~]+")) return "";
        try {
            URI uri = URI.create(value);
            if ("https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null
                    && uri.getRawUserInfo() == null && uri.getPort() == -1) return value;
        } catch (IllegalArgumentException ignored) {
            // 不正なリンクがあっても作品自体は読み込める。
        }
        return "";
    }

    public void write(FriendlyByteBuf buffer) {
        buffer.writeUtf(title, 128);
        buffer.writeUtf(author, 64);
        buffer.writeUtf(link, 256);
    }

    public static WorkInfo read(FriendlyByteBuf buffer) {
        return new WorkInfo(buffer.readUtf(128), buffer.readUtf(64), buffer.readUtf(256));
    }
}
