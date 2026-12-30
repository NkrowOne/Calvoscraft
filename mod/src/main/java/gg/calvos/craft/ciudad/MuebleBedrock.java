package gg.calvos.craft.ciudad;

import com.google.gson.JsonArray;
import eu.pb4.polymer.virtualentity.api.ElementHolder;
import eu.pb4.polymer.virtualentity.api.elements.SimpleEntityElement;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.Vec3;

/**
 * Los muebles de TSA Decorations que ponen los jugadores, para los de Bedrock. Los del dibujo de la ciudad son bloques (Muebles.CON_FORMA), que pesan menos; de estos puede haber cualquiera y mirando a cualquier lado.
 * Como en Senales, es un cristal del End que {@link gg.calvos.craft.red.ExtensionGeyser} cambia por el mueble. En su identificador van el modelo y el giro.
 */
public final class MuebleBedrock extends SimpleEntityElement {
	private static final long MARCA = 0xCA17_0005_4D4F_4245L;
	private static final Map<String, Integer> MODELOS = new HashMap<>();
	private final UUID id;

	static {
		JsonArray a = Boceto.json("muebles_modelos.json").getAsJsonArray("modelos");
		for (int i = 0; i < a.size(); i++) {
			MODELOS.put(a.get(i).getAsString(), i);
		}
	}

	private MuebleBedrock(int modelo, int octavos) {
		super(EntityTypes.END_CRYSTAL);
		this.id = new UUID(MARCA, (long) this.getEntityId() << 32 | modelo << 3 | octavos);
		this.setOffset(new Vec3(0, -0.5, 0));
		this.setVisibilityPredicate(Adorno::esBedrock);
	}

	/** Si ese mueble tiene aquí su modelo. */
	static boolean hay(BlockState mueble) {
		return MODELOS.containsKey(BuiltInRegistries.BLOCK.getKey(mueble.getBlock()).getPath()) && octavos(mueble) >= 0;
	}

	/** Se añade la primera vez que alguien de Bedrock se acerca. */
	public static boolean poner(ElementHolder figura, BlockState mueble) {
		if (!Muebles.conFigura(mueble)) {
			return false;
		}
		if (figura.getElements().stream().noneMatch(e -> e instanceof MuebleBedrock)) {
			figura.addElement(new MuebleBedrock(MODELOS.get(BuiltInRegistries.BLOCK.getKey(mueble.getBlock()).getPath()), octavos(mueble)));
		}
		return true;
	}

	private static int octavos(BlockState mueble) {
		for (Property<?> p : mueble.getProperties()) {
			if (p instanceof IntegerProperty n && p.getName().equals("rotation")) {
				return mueble.getValue(n) & 7;
			}
		}
		return -1;
	}

	static FigurasBedrock.Figura de(UUID id) {
		if (id.getMostSignificantBits() != MARCA) {
			return null;
		}
		int dato = (int) id.getLeastSignificantBits();
		// En Java, el giro 0 mira al norte; una entidad de Bedrock, al sur.
		return new FigurasBedrock.Figura("mueble", Map.of("cual", (float) (dato >> 3), "giro", (float) ((dato & 7) * 45 + 180) % 360), Map.of());
	}

	@Override
	protected Packet<ClientGamePacketListener> createSpawnPacket(ServerPlayer j) {
		Vec3 p = this.getCurrentPos();
		return new ClientboundAddEntityPacket(this.getEntityId(), this.id, p.x, p.y, p.z, 0, 0, EntityTypes.END_CRYSTAL, 0, Vec3.ZERO, 0);
	}
}
