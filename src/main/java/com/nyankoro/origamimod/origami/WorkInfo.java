package com.nyankoro.origamimod.origami;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.FriendlyByteBuf;

import java.net.URI;
import java.util.List;
import java.util.stream.Stream;

// 画像を再利用する場合も作品情報はアイテムごとに保持する。
public record WorkInfo(String title, String author, List<String> links) {
    public static final int MAX_LINKS = 6;
    public static final WorkInfo EMPTY = new WorkInfo("", "", List.of());
    public static final Codec<WorkInfo> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.optionalFieldOf("title", "").forGetter(WorkInfo::title),
            Codec.STRING.optionalFieldOf("author", "").forGetter(WorkInfo::author),
            Codec.STRING.optionalFieldOf("link", "").forGetter(w -> ""),
            Codec.STRING.listOf().optionalFieldOf("links", List.of()).forGetter(WorkInfo::links)
    ).apply(i, WorkInfo::new));

    public WorkInfo(String title, String author, String legacy, List<String> links) {
        this(title, author, Stream.concat(Stream.ofNullable(legacy),
                links == null ? Stream.empty() : links.stream()).toList());
    }

    public WorkInfo {
        title = clean(title, 128);
        author = clean(author, 64);
        links = links.stream().map(WorkInfo::safeLink).filter(url -> !url.isEmpty())
                .distinct().limit(MAX_LINKS).toList();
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
        buffer.writeVarInt(links.size());
        for (String link : links) buffer.writeUtf(link, 256);
    }

    public static WorkInfo read(FriendlyByteBuf buffer) {
        String title = buffer.readUtf(128);
        String author = buffer.readUtf(64);
        int count = buffer.readVarInt();
        if (count < 0 || count > MAX_LINKS) throw new IllegalArgumentException("Invalid work link count");
        var links = new java.util.ArrayList<String>(count);
        for (int i = 0; i < count; i++) links.add(buffer.readUtf(256));
        return new WorkInfo(title, author, links);
    }
}
