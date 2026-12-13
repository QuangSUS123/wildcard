package vn.wildcard;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.Supplier;

/** Gói tin giữa máy chủ và client (kênh Forge SimpleChannel, Forge 1.20.1). */
public final class Net {
    public static final int VOTE = 0, REROLL = 1, OPENED = 2, CLOSED = 3;
    private static final String PROTOCOL = "1";

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation("wildcard", "main"), () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);

    /** Trạng thái bảng bầu thẻ (JSON), máy chủ gửi xuống client. */
    public record State(String json) {
        static void encode(State m, FriendlyByteBuf buf) { buf.writeUtf(m.json(), 32767); }

        static State decode(FriendlyByteBuf buf) { return new State(buf.readUtf(32767)); }

        static void handle(State m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> vn.wildcard.client.ClientHandlers.state(m.json()));
            ctx.get().setPacketHandled(true);
        }
    }

    /** Cờ cho client: bit 0 = đảo điều khiển; mining/jump = chỉ số x1000 (client tự áp dụng). */
    public record Flags(int bits, int mining, int jump) {
        static void encode(Flags m, FriendlyByteBuf buf) {
            buf.writeVarInt(m.bits());
            buf.writeVarInt(m.mining());
            buf.writeVarInt(m.jump());
        }

        static Flags decode(FriendlyByteBuf buf) { return new Flags(buf.readVarInt(), buf.readVarInt(), buf.readVarInt()); }

        static void handle(Flags m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> vn.wildcard.client.ClientHandlers.flags(m.bits(), m.mining(), m.jump()));
            ctx.get().setPacketHandled(true);
        }
    }

    /** "kind" là VOTE / REROLL / OPENED / CLOSED. */
    public record Action(int kind, int index) {
        static void encode(Action m, FriendlyByteBuf buf) {
            buf.writeVarInt(m.kind());
            buf.writeVarInt(m.index());
        }

        static Action decode(FriendlyByteBuf buf) { return new Action(buf.readVarInt(), buf.readVarInt()); }

        static void handle(Action m, Supplier<NetworkEvent.Context> ctx) {
            ServerPlayer player = ctx.get().getSender();
            ctx.get().enqueueWork(() -> {
                if (player != null) WildcardMod.action(player, m.kind(), m.index());
            });
            ctx.get().setPacketHandled(true);
        }
    }

    /** Gọi một lần lúc nạp mod để đăng ký các gói tin. */
    static void init() {
        CHANNEL.registerMessage(0, State.class, State::encode, State::decode, State::handle);
        CHANNEL.registerMessage(1, Flags.class, Flags::encode, Flags::decode, Flags::handle);
        CHANNEL.registerMessage(2, Action.class, Action::encode, Action::decode, Action::handle);
    }

    public static boolean canSend(ServerPlayer player) {
        return CHANNEL.isRemotePresent(player.connection.connection);
    }

    static void sendState(ServerPlayer player, String json) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new State(json));
    }

    static void sendFlags(ServerPlayer player, int bits, int mining, int jump) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new Flags(bits, mining, jump));
    }

    public static void sendToServer(Action action) {
        CHANNEL.sendToServer(action);
    }

    private Net() {}
}
