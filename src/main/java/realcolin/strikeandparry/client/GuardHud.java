package realcolin.strikeandparry.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.HumanoidArm;
import realcolin.strikeandparry.StrikeandParry;
import realcolin.strikeandparry.combat.CombatState;

final class GuardHud {
    private static final Component LABEL = Component.translatable("hud.strikeandparry.guard");
    private static final int HOTBAR_HALF_WIDTH = 91;
    private static final int HOTBAR_GAP = 6;
    private static final int BAR_WIDTH = 42;
    private static final int BAR_HEIGHT = 6;

    static void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        var minecraft = Minecraft.getInstance();
        var player = minecraft.player;
        if (player == null || !player.isAlive() || player.isSpectator() || minecraft.gui.hud.isHidden())
            return;

        var screenWidth = graphics.guiWidth();
        var center = screenWidth / 2;
        var x = player.getMainArm() == HumanoidArm.RIGHT
                ? center + HOTBAR_HALF_WIDTH + HOTBAR_GAP
                : center - HOTBAR_HALF_WIDTH - HOTBAR_GAP - BAR_WIDTH;
        var y = graphics.guiHeight() - 9;
        if (x < 4 || x + BAR_WIDTH > screenWidth - 4) {
            x = center - BAR_WIDTH / 2;
            y = graphics.guiHeight() / 2 + 24;
        }

        var guard = player.getData(StrikeandParry.COMBAT_STATE_ATTACHMENT).getGuard();
        graphics.centeredText(minecraft.font, LABEL, x + BAR_WIDTH / 2, y - 10, 0xFFF4EEE1);
        graphics.fill(x, y, x + BAR_WIDTH, y + BAR_HEIGHT, 0xFF161313);
        graphics.fill(x + 1, y + 1, x + BAR_WIDTH - 1, y + BAR_HEIGHT - 1, 0xFF403832);
        if (guard > 0) {
            var fillWidth = Math.max(1, guard * (BAR_WIDTH - 2) / CombatState.MAX_GUARD);
            graphics.fill(x + 1, y + 1, x + 1 + fillWidth, y + BAR_HEIGHT - 1, 0xFFE2AC58);
        }
    }
}
