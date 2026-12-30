package realcolin.strikeandparry.client;

import net.minecraft.client.Minecraft;
import realcolin.strikeandparry.StrikeandParry;

public final class ClientState {
    static boolean isWeaponSwitchLocked() {
        var player = Minecraft.getInstance().player;
        return player != null && player.getData(StrikeandParry.ATTACK_MOVEMENT_SLOWED);
    }
}
