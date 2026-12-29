package realcolin.strikeandparry;

import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingSwapItemsEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerSwitchHotbarSlotEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.player.SweepAttackEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import realcolin.strikeandparry.combat.CombatController;
import realcolin.strikeandparry.network.ParryInputPayload;
import realcolin.strikeandparry.network.PlayAnimationPayload;
import realcolin.strikeandparry.network.TryStartAttackPayload;
import realcolin.strikeandparry.network.PayloadHandler;

@EventBusSubscriber(modid = Constants.MOD_ID)
public class EventHandler {

    @SubscribeEvent
    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        final PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(TryStartAttackPayload.TYPE, TryStartAttackPayload.STREAM_CODEC, PayloadHandler::handleTryStartAttack);
        registrar.playToServer(ParryInputPayload.TYPE, ParryInputPayload.STREAM_CODEC, PayloadHandler::handleParryInput);
        registrar.playToClient(PlayAnimationPayload.TYPE, PlayAnimationPayload.STREAM_CODEC);
    }

    @SubscribeEvent
    public static void tickEntities(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof LivingEntity livingEntity))
            return;

        if (livingEntity.level().isClientSide())
            return;

        CombatController.tickCombat(livingEntity);
    }

    @SubscribeEvent
    public static void onSwitchHotbarSlot(PlayerSwitchHotbarSlotEvent.Pre event) {
        if (event.getEntity() instanceof ServerPlayer player
                && player.getData(StrikeandParry.COMBAT_STATE_ATTACHMENT).isActing()) {
            event.setCanceled(true);
            player.connection.send(new ClientboundSetHeldSlotPacket(player.getInventory().getSelectedSlot()));
        }
    }

    @SubscribeEvent
    public static void onSwitchedHotbarSlot(PlayerSwitchHotbarSlotEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player
                && event.getOldSlotIndex() != event.getNewSlotIndex()) {
            player.getData(StrikeandParry.COMBAT_STATE_ATTACHMENT).reset();
        }
    }

    @SubscribeEvent
    public static void onSwapHands(LivingSwapItemsEvent.Hands event) {
        if (event.getEntity() instanceof ServerPlayer player
                && player.getData(StrikeandParry.COMBAT_STATE_ATTACHMENT).isActing()) {
            event.setCanceled(true);
            player.inventoryMenu.sendAllDataToRemote();
        }
    }

    @SubscribeEvent
    public static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player)
                || !player.getData(StrikeandParry.COMBAT_STATE_ATTACHMENT).isActing())
            return;

        var action = event.getAction();
        if (action == PlayerInteractEvent.LeftClickBlock.Action.START
                || action == PlayerInteractEvent.LeftClickBlock.Action.STOP)
            event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onBreakBlock(BreakBlockEvent event) {
        if (event.getPlayer() instanceof ServerPlayer player
                && player.getData(StrikeandParry.COMBAT_STATE_ATTACHMENT).isActing()) {
            event.setCanceled(true);
            event.setNotifyClient(true);
        }
    }

    @SubscribeEvent
    public static void onVanillaAttack(AttackEntityEvent event) {
        if (event.getEntity() instanceof ServerPlayer)
            event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onVanillaSweep(SweepAttackEvent event) {
        event.setSweeping(false);
    }
}
