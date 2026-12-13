package vn.wildcard.client;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import vn.wildcard.Events;

/** Chỉ nạp trên client: đảo điều khiển khi có sự kiện, trả cờ về mặc định khi thoát thế giới. */
@Mod.EventBusSubscriber(modid = "wildcard", bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class ClientInit {
    @SubscribeEvent
    public static void onInput(MovementInputUpdateEvent event) {
        if (!Events.invert) return;
        var input = event.getInput();
        input.leftImpulse = -input.leftImpulse;
        input.forwardImpulse = -input.forwardImpulse;
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        Events.invert = false;
        Events.mining = 0;
        Events.jump = 0;
    }

    private ClientInit() {}
}
