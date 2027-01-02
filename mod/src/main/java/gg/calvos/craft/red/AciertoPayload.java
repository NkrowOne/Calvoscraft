package gg.calvos.craft.red;

import gg.calvos.craft.CalvosCraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Cómo le ha salido una nota de una canción a quien la toca con el modpack: solo sirve para que los vecinos reaccionen. @param vale de 0, fallada, a 100, clavada */
public record AciertoPayload(byte vale) implements CustomPacketPayload {
	public static final Type<AciertoPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "acierto"));
	public static final StreamCodec<FriendlyByteBuf, AciertoPayload> STREAM_CODEC = StreamCodec.of((b, a) -> b.writeByte(a.vale), b -> new AciertoPayload(b.readByte()));

	@Override
	public Type<AciertoPayload> type() {
		return TYPE;
	}
}
