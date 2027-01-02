package gg.calvos.craft.ciudad;

import eu.pb4.polymer.virtualentity.api.elements.SimpleEntityElement;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.phys.Vec3;

/** Una obra o un objeto expuesto que forma parte de un bloque, para los de Bedrock. Como en {@link MuebleBedrock}, es un cristal del End con el dibujo escrito en su identificador: no hay que recordarlo ni reponerlo. */
public final class ObraBedrock extends SimpleEntityElement {
	private static final long MARCA = 0xCA17_0006_4F42_5241L;
	private static final int OBJETO = 1 << 30;
	private final UUID id;

	private ObraBedrock(int dato, Vec3 donde) {
		super(EntityTypes.END_CRYSTAL);
		this.id = new UUID(MARCA, (long) this.getEntityId() << 32 | dato);
		// En los modelos, el centro está a medio bloque de la base.
		this.setOffset(donde.add(0, -0.5, 0));
		this.setVisibilityPredicate(Adorno::esBedrock);
	}

	/** @param centro dónde cae el centro del modelo, desde el del bloque */
	public static ObraBedrock de(String modelo, Direction mira, Vec3 centro) {
		return new ObraBedrock(FigurasBedrock.obra(modelo) << 2 | mira.get2DDataValue(), centro);
	}

	/**
	 * @param invertido boca abajo
	 * @return null si no está dibujado
	 */
	public static ObraBedrock objeto(String modelo, Direction mira, Vec3 centro, boolean invertido, float escala) {
		int cual = FigurasBedrock.expuesto(modelo);
		return cual < 0 ? null : new ObraBedrock(OBJETO | Math.min(Math.round(escala * 1000), 4095) << 13 | (invertido ? 1 : 0) << 12 | cual << 2 | mira.get2DDataValue(), centro);
	}

	static FigurasBedrock.Figura de(UUID id) {
		if (id.getMostSignificantBits() != MARCA) {
			return null;
		}
		int dato = (int) id.getLeastSignificantBits();
		float cual = dato >> 2 & 1023, giro = (dato & 3) * 90;
		return (dato & OBJETO) == 0 ? new FigurasBedrock.Figura("obra", Map.of("cual", cual, "giro", giro), Map.of())
			: new FigurasBedrock.Figura("expuesto", Map.of("cual", cual, "giro", giro, "vuelta", (dato >> 12 & 1) * 180F, "escala", (dato >> 13 & 4095) / 1000F), Map.of());
	}

	@Override
	protected Packet<ClientGamePacketListener> createSpawnPacket(ServerPlayer j) {
		Vec3 p = this.getCurrentPos();
		return new ClientboundAddEntityPacket(this.getEntityId(), this.id, p.x, p.y, p.z, 0, 0, EntityTypes.END_CRYSTAL, 0, Vec3.ZERO, 0);
	}
}
