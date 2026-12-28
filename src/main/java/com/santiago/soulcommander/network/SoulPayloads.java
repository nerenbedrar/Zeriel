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

    /**
     * Client -> server: shift + hold skill key + mouse wheel changes the
     * selected Convert amount by this many 1,000 steps (Santiago,
     * 2026-12-28, Convert A). Server validates the sender has Soul
     * Commander and clamps the step count; the amount itself has no maximum.
     */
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
     * Server -> client: while possessing (coexistence, not takeover), the
     * client camera entity is the host mob, so the wielder sees from the
     * mob's perspective and cannot look around freely; the player model is
     * hidden. hostEntityId -1 / active false restores the player camera
     * (detach, takeover, death, disconnect). Santiago, 2026-12-28.
     */
    public record PossessCamera(int hostEntityId, boolean active) implements CustomPacketPayload {
        public static final Type<PossessCamera> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(SoulCommanderMod.MODID, "possess_camera"));
        public static final StreamCodec<RegistryFriendlyByteBuf, PossessCamera> CODEC =
                StreamCodec.composite(ByteBufCodecs.VAR_INT, PossessCamera::hostEntityId,
                        ByteBufCodecs.BOOL, PossessCamera::active, PossessCamera::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
