package com.nyankoro.origamimod.origami;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

import java.util.Objects;


/*
 * 1個のOrigami ItemStackが持つ情報。
 *
 * origamiId:
 *   将来の「作品そのもの」の識別ID。
 *   現段階では未使用。
 *
 * visualAssetId:
 *   front.png / back.png の描画Assetを
 *   識別するSHA-256 ID。
 *
 * 画像本体はItemStackには保存しない。
 */
public record OrigamiItemData(
        String origamiId,
        String creasePatternId,
        String visualAssetId,
        String useType,
        int frontColor,
        int backColor,
        int edgeColor,
        boolean backSideOutward,
        int angle,
        WorkInfo work
) {

    public static final String UNASSIGNED =
            "unassigned";


    /*
     * /giveなどで通常生成された場合。
     */
    public static final OrigamiItemData DEFAULT =
            new OrigamiItemData(
                    UNASSIGNED,
                    UNASSIGNED,
                    UNASSIGNED,
                    "WALL",
                    0xFFFFC857,
                    0xFF4EA5D9,
                    0xFF202020,
                    false,
                    0,
                    WorkInfo.EMPTY
            );


    /*
     * ワールド保存用。
     *
     * visual_asset_idはoptionalにしておき、
     * このフィールド追加前に作られた
     * 開発用ItemStackも読み込めるようにする。
     */
    public static final Codec<OrigamiItemData> CODEC =
            RecordCodecBuilder.create(
                    instance ->
                            instance.group(
                                            Codec.STRING
                                                    .fieldOf(
                                                            "origami_id"
                                                    )
                                                    .forGetter(
                                                            OrigamiItemData::origamiId
                                                    ),

                                            Codec.STRING
                                                    .optionalFieldOf(
                                                            "crease_pattern_id",
                                                            UNASSIGNED
                                                    )
                                                    .forGetter(
                                                            OrigamiItemData::creasePatternId
                                                    ),

                                            Codec.STRING
                                                    .optionalFieldOf(
                                                            "visual_asset_id",
                                                            UNASSIGNED
                                                    )
                                                    .forGetter(
                                                            OrigamiItemData::visualAssetId
                                                    ),

                                            Codec.STRING
                                                    .fieldOf(
                                                            "use_type"
                                                    )
                                                    .forGetter(
                                                            OrigamiItemData::useType
                                                    ),

                                            Codec.INT
                                                    .fieldOf(
                                                            "front_color"
                                                    )
                                                    .forGetter(
                                                            OrigamiItemData::frontColor
                                                    ),

                                            Codec.INT
                                                    .fieldOf(
                                                            "back_color"
                                                    )
                                                    .forGetter(
                                                            OrigamiItemData::backColor
                                                    ),

                                            Codec.INT
                                                    .fieldOf(
                                                            "edge_color"
                                                    )
                                                    .forGetter(
                                                            OrigamiItemData::edgeColor
                                                    ),

                                            Codec.BOOL
                                                    .optionalFieldOf(
                                                            "back_side_outward",
                                                            false
                                                    )
                                                    .forGetter(
                                                            OrigamiItemData::backSideOutward
                                                    ),

                                            Codec.INT
                                                    .fieldOf(
                                                            "angle"
                                                    )
                                                    .forGetter(
                                                            OrigamiItemData::angle
                                                    ),
                                            WorkInfo.CODEC.optionalFieldOf("work", WorkInfo.EMPTY)
                                                    .forGetter(OrigamiItemData::work)
                                    )
                                    .apply(
                                            instance,
                                            OrigamiItemData::new
                                    )
            );


    /*
     * Server <-> Client同期用。
     */
    public static final StreamCodec<
            RegistryFriendlyByteBuf,
            OrigamiItemData
            >
            STREAM_CODEC =
            StreamCodec.of(
                    (buffer, data) -> {

                        buffer.writeUtf(
                                data.origamiId()
                        );

                        buffer.writeUtf(
                                data.creasePatternId()
                        );

                        buffer.writeUtf(
                                data.visualAssetId()
                        );

                        buffer.writeUtf(
                                data.useType()
                        );

                        buffer.writeInt(
                                data.frontColor()
                        );

                        buffer.writeInt(
                                data.backColor()
                        );

                        buffer.writeInt(
                                data.edgeColor()
                        );

                        buffer.writeBoolean(
                                data.backSideOutward()
                        );

                        buffer.writeInt(
                                data.angle()
                        );
                        data.work().write(buffer);
                    },

                    buffer ->
                            new OrigamiItemData(
                                    buffer.readUtf(),     // origamiId
                                    buffer.readUtf(),     // creasePatternId
                                    buffer.readUtf(),     // visualAssetId
                                    buffer.readUtf(),     // useType
                                    buffer.readInt(),
                                    buffer.readInt(),
                                    buffer.readInt(),
                                    buffer.readBoolean(),
                                    buffer.readInt(),
                                    WorkInfo.read(buffer)
                            )
            );


    public OrigamiItemData {

        Objects.requireNonNull(
                origamiId
        );

        Objects.requireNonNull(
                creasePatternId
        );

        Objects.requireNonNull(
                visualAssetId
        );

        Objects.requireNonNull(
                useType
        );


        if (origamiId.isBlank()) {

            origamiId =
                    UNASSIGNED;
        }

        if (creasePatternId.isBlank()) {

            creasePatternId =
                    UNASSIGNED;
        }


        if (visualAssetId.isBlank()) {

            visualAssetId =
                    UNASSIGNED;
        }


        if (useType.isBlank()) {

            useType =
                    "WALL";
        }


        angle =
                normalizeAngle(
                        angle
                );
    }

    public boolean hasCreasePattern() {

        return CreasePatternId
                .isValidFormat(
                        creasePatternId
                );
    }


    public boolean hasOrigamiId() {

        return !UNASSIGNED.equals(
                origamiId
        );
    }


    public boolean hasVisualAsset() {

        return OrigamiVisualAssetId
                .isValidFormat(
                        visualAssetId
                );
    }


    private static int normalizeAngle(
            int angle
    ) {

        int result =
                angle % 360;


        if (result < 0) {

            result +=
                    360;
        }


        return result;
    }
}
