package realcolin.strikeandparry.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.NonNull;
import realcolin.strikeandparry.Constants;

public record ParryInputPayload(boolean held) implements CustomPacketPayload {

    public static final Type<ParryInputPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(Constants.MOD_ID, "parry_input")
    );

    public static final StreamCodec<ByteBuf, ParryInputPayload> STREAM_CODEC =
            ByteBufCodecs.BOOL.map(ParryInputPayload::new, ParryInputPayload::held);

    @Override
    public @NonNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
