package realcolin.strikeandparry;

import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.attachment.AttachmentSyncHandler;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.ModContainer;
import org.jspecify.annotations.Nullable;
import realcolin.strikeandparry.combat.CombatState;

import java.util.function.Supplier;

@Mod(Constants.MOD_ID)
public class StrikeandParry {

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Constants.MOD_ID);

    public static final Supplier<AttachmentType<CombatState>> COMBAT_STATE_ATTACHMENT = ATTACHMENT_TYPES.register(
            "combat_state", () -> AttachmentType.builder(CombatState::new)
                    .sync(new AttachmentSyncHandler<CombatState>() {
                        @Override
                        public boolean sendToPlayer(IAttachmentHolder holder, ServerPlayer player) {
                            return holder == player;
                        }

                        @Override
                        public void write(RegistryFriendlyByteBuf buf, CombatState state, boolean initialSync) {
                            buf.writeVarInt(state.getGuard());
                        }

                        @Override
                        public CombatState read(IAttachmentHolder holder, RegistryFriendlyByteBuf buf, @Nullable CombatState previousValue) {
                            var state = previousValue == null ? new CombatState() : previousValue;
                            state.setGuard(buf.readVarInt());
                            return state;
                        }
                    })
                    .build());

    public static final Supplier<AttachmentType<Boolean>> ATTACK_MOVEMENT_SLOWED = ATTACHMENT_TYPES.register(
            "attack_movement_slowed", () -> AttachmentType.builder(() -> false)
                    .sync(ByteBufCodecs.BOOL)
                    .build());

    public StrikeandParry(IEventBus modEventBus, ModContainer modContainer) {

        ATTACHMENT_TYPES.register(modEventBus);
    }
}
