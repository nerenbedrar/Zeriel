package com.santiago.soulcommander.network;

import com.santiago.soulcommander.SoulCommanderMod;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.UUID;

public final class SoulPayloads {
    private SoulPayloads() {}

    /** Syncs the permanent angelic model change (wings/horns/halo) to clients. */
    public record WingsSync(UUID player, boolean angelic) implements CustomPacketPayload {
        public static final Type<WingsSync> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(SoulCommanderMod.MODID, "wings_sync"));
        public static final StreamCodec<RegistryFriendlyByteBuf, WingsSync> CODEC =
                StreamCodec.composite(UUIDUtil.STREAM_CODEC, WingsSync::player,
                        ByteBufCodecs.BOOL, WingsSync::angelic, WingsSync::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Syncs Alcmion black wings/golden apple/deer horns visibility. */
    public record AlcmionSync(UUID player, boolean alcmion) implements CustomPacketPayload {
        public static final Type<AlcmionSync> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(SoulCommanderMod.MODID, "alcmion_sync"));
        public static final StreamCodec<RegistryFriendlyByteBuf, AlcmionSync> CODEC =
                StreamCodec.composite(UUIDUtil.STREAM_CODEC, AlcmionSync::player,
                        ByteBufCodecs.BOOL, AlcmionSync::alcmion, AlcmionSync::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /**
     * Client -> server: shift + hold skill key + mouse wheel changes the
     * selected Convert amount by this many 1,000 steps (Santiago,
     * 2026-12-28, Convert A). Server validates the sender has Soul
     * Commander and clamps the step count; the amount itself has no maximum.
     */
    /**
     * Client -> server: RACE_ABILITY key (R by default) pressed. Angelic
     * form grants the same innate creative flight daemon races toggle
     * with that key (Tensura has_creative_flight race tag); the server
     * toggles it only for angelic players whose race does not already
     * provide it. Santiago, 2026-12-28.
     */
    public record ToggleAngelicFlight() implements CustomPacketPayload {
        public static final Type<ToggleAngelicFlight> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(SoulCommanderMod.MODID,
                        "toggle_angelic_flight"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ToggleAngelicFlight> CODEC =
                StreamCodec.unit(new ToggleAngelicFlight());

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record ConvertAmount(int wheelSteps) implements CustomPacketPayload {
        public static final Type<ConvertAmount> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(SoulCommanderMod.MODID, "convert_amount"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ConvertAmount> CODEC =
                StreamCodec.composite(ByteBufCodecs.VAR_INT, ConvertAmount::wheelSteps,
                        ConvertAmount::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * Server -> client: while possessing AND in takeover the client camera
     * entity is the host mob and the player model/hand are hidden, so the
     * visible body is the creature's. lockRotation=true only for
     * coexistence Possess (no free look, rotation glued to the host);
     * Takeover sends lockRotation=false because the wielder drives the
     * body and looks freely from its perspective (Santiago client test
     * 1.6.2, 2026-12-28: takeover must give the actual body, not expel).
     * hostEntityId -1 / active false restores the player camera
     * (detach, death, disconnect). Protocol "4".
     */
    public record PossessCamera(int hostEntityId, boolean active, boolean lockRotation)
            implements CustomPacketPayload {
        public static final Type<PossessCamera> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(SoulCommanderMod.MODID, "possess_camera"));
        public static final StreamCodec<RegistryFriendlyByteBuf, PossessCamera> CODEC =
                StreamCodec.composite(ByteBufCodecs.VAR_INT, PossessCamera::hostEntityId,
                        ByteBufCodecs.BOOL, PossessCamera::active,
                        ByteBufCodecs.BOOL, PossessCamera::lockRotation, PossessCamera::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
