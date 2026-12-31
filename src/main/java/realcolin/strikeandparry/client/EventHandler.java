package realcolin.strikeandparry.client;

import com.zigythebird.playeranim.animation.PlayerAnimationController;
import com.zigythebird.playeranim.api.PlayerAnimationFactory;
import com.zigythebird.playeranimcore.animation.layered.modifier.FirstPersonOffsetModifier;
import com.zigythebird.playeranimcore.api.firstPerson.FirstPersonConfiguration;
import com.zigythebird.playeranimcore.api.firstPerson.FirstPersonMode;
import com.zigythebird.playeranimcore.enums.PlayState;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.client.renderstate.RegisterRenderStateModifiersEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import realcolin.strikeandparry.Constants;
import realcolin.strikeandparry.client.anim.AttackBodyAlignment;
import realcolin.strikeandparry.client.anim.AttackAimModifier;
import realcolin.strikeandparry.client.anim.LegMovementModifier;
import realcolin.strikeandparry.network.ParryInputPayload;
import realcolin.strikeandparry.network.PlayAnimationPayload;
import realcolin.strikeandparry.network.TryStartAttackPayload;

@EventBusSubscriber(modid = Constants.MOD_ID, value = Dist.CLIENT)
public class EventHandler {
    private static boolean lastParryHeld;

    @SubscribeEvent
    static void registerKeyMappings(RegisterKeyMappingsEvent event) {
        Keybinds.init();
        event.registerCategory(Keybinds.COMBAT);
        event.register(Keybinds.DEV_TEST);
        event.register(Keybinds.PARRY);
    }

    @SubscribeEvent
    static void registerGuiLayers(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.HOTBAR,
                Identifier.fromNamespaceAndPath(Constants.MOD_ID, "guard"), GuardHud::render);
    }

    @SubscribeEvent
    static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(
                Constants.PAL_ID,
                1500,
                player -> {
                    var controller = new PlayerAnimationController(
                            player, (_, _, _) -> PlayState.STOP
                    );

                    controller.setFirstPersonMode(FirstPersonMode.THIRD_PERSON_MODEL);
                    controller.setFirstPersonFollowsCamera(true);

                    controller.setFirstPersonConfiguration(
                            new FirstPersonConfiguration().setShowLeftArm(true).setShowRightArm(true)
                    );

                    controller.addModifier(new FirstPersonOffsetModifier(), 0);
                    // Wrap speed modifiers and attack crossfades so released legs
                    // cannot be restored by a previous animation's snapshot.
                    controller.addModifierBefore(new LegMovementModifier(player));
                    controller.addModifierBefore(new AttackAimModifier(player));

                    return controller;
                }));
    }

    @SubscribeEvent
    static void registerRenderStateModifiers(RegisterRenderStateModifiersEvent event) {
        event.registerAvatarEntityModifier(new AttackBodyAlignment());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void beforePlayerRender(RenderPlayerEvent.Pre<?> event) {
        AttackBodyAlignment.beginFirstPersonRender(event.getRenderState(), event.getPoseStack());
    }

    @SubscribeEvent
    static void afterPlayerRender(RenderPlayerEvent.Post<?> event) {
        AttackBodyAlignment.endFirstPersonRender(event.getRenderState(), event.getPoseStack());
    }

    @SubscribeEvent
    static void registerClientPayloadHandlers(RegisterClientPayloadHandlersEvent event) {
        event.register(PlayAnimationPayload.TYPE, PayloadHandler::handlePlayAnimation);
    }

    @SubscribeEvent
    static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        lastParryHeld = false;
    }

    @SubscribeEvent
    static void onPlayerClone(ClientPlayerNetworkEvent.Clone event) {
        lastParryHeld = false;
    }

    @SuppressWarnings("StatementWithEmptyBody")
    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Pre event) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || !mc.player.isAlive() || mc.player.isSpectator()) {
            lastParryHeld = false;
            return;
        }

        var paused = mc.isPaused();
        var parryHeld = !paused && mc.gui.screen() == null && Keybinds.PARRY.isDown();
        if (parryHeld != lastParryHeld) {
            ClientPacketDistributor.sendToServer(new ParryInputPayload(parryHeld));
            lastParryHeld = parryHeld;
        }

        if (paused)
            return;

        /*
            Drain queued hotbar and hand-swap input while the server has equipment locked.
         */
        if (ClientState.isWeaponSwitchLocked()) {
            for (var key : mc.options.keyHotbarSlots)
                while (key.consumeClick())
                    ;

            while (mc.options.keySwapOffhand.consumeClick())
                ;
        }
    }

    @SubscribeEvent
    static void onMouseScroll(InputEvent.MouseScrollingEvent event) {
        if (ClientState.isWeaponSwitchLocked())
            event.setCanceled(true);
    }

    /*
        Stop the block break animation from playing on the client during an attack.
     */
    @SubscribeEvent
    static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (!event.getLevel().isClientSide() || !ClientState.isWeaponSwitchLocked())
            return;

        var action = event.getAction();
        if (action == PlayerInteractEvent.LeftClickBlock.Action.START
                || action == PlayerInteractEvent.LeftClickBlock.Action.CLIENT_HOLD) {
            event.setCanceled(true);
            var mc = Minecraft.getInstance();
            if (mc.gameMode != null)
                mc.gameMode.stopDestroyBlock();
        }
    }

    // TODO this needs to be cleaned up, reorganized, properly commented, etc
    @SubscribeEvent
    static void onInteractionKey(InputEvent.InteractionKeyMappingTriggered event) {
        if (event.isPickBlock() && ClientState.isWeaponSwitchLocked()) {
            event.setSwingHand(false);
            event.setCanceled(true);
            return;
        }

        if (!event.isAttack())
            return;

        var mc = Minecraft.getInstance();
        if (mc.player == null)
            return;

        if (!mc.player.isAlive() || mc.player.isSpectator())
            return;

        var hitResult = mc.hitResult;
        var stack = mc.player.getMainHandItem();

        if (hitResult != null && hitResult.getType() == HitResult.Type.BLOCK && canMine(stack)) {
            if (ClientState.isWeaponSwitchLocked()) {
                event.setSwingHand(false);
                event.setCanceled(true);
                if (mc.gameMode != null)
                    mc.gameMode.stopDestroyBlock();
            }
            return;
        }

        event.setSwingHand(false);
        event.setCanceled(true);
        if (mc.player.getAttributeValue(Attributes.ATTACK_SPEED) <= 0.0)
            return;

        // Match vanilla's ordering: synchronize the selected weapon before attacking.
        mc.player.connection.send(new ServerboundSetCarriedItemPacket(mc.player.getInventory().getSelectedSlot()));
        ClientPacketDistributor.sendToServer(new TryStartAttackPayload());
    }

    private static boolean canMine(ItemStack stack) {
        return !(stack.is(ItemTags.SPEARS) || stack.is(Items.MACE));
    }
}
