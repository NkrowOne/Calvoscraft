package gg.calvos.craft.ciudad;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import eu.pb4.polymer.virtualentity.api.ElementHolder;
import eu.pb4.polymer.virtualentity.api.elements.SimpleEntityElement;
import eu.pb4.polymer.virtualentity.api.elements.VirtualElement;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Los muebles que ponen los jugadores, para los de Bedrock. Los del dibujo de la ciudad son bloques (Muebles.CON_FORMA), que pesan menos; de estos puede haber cualquiera y mirando a cualquier lado.
 * Como en Senales, es un cristal del End que {@link gg.calvos.craft.red.ExtensionGeyser} cambia por el mueble. En su identificador van el modelo y el giro.
 */
public final class MuebleBedrock extends SimpleEntityElement {
	private static final long MARCA = 0xCA17_0005_4D4F_4245L;
	/** Qué dibujo le toca a cada mueble y cuántos octavos de vuelta da de más. Si gira con su propiedad «rotation», todos sus estados comparten dibujo. */
	private static final Map<BlockState, int[]> MODELOS = new IdentityHashMap<>();
	/** Bloques invisibles, según los píxeles que miden de alto; el primero no estorba al pasar y los dos últimos, bajo y alto, alumbran. */
	private static final BlockState[] HUECOS = new BlockState[19];
	private final BlockState mueble;
	private final UUID id;

	/** Cuando los mods ya han registrado sus bloques. */
	static void cargar() {
		JsonObject todo = Boceto.json("muebles_modelos.json");
		for (int i = 0; i < HUECOS.length; i++) {
			HUECOS[i] = Boceto.bloque(todo.getAsJsonArray("huecos").get(i).getAsString());
		}
		for (Map.Entry<String, JsonElement> e : todo.getAsJsonObject("modelos").entrySet()) {
			// Entre corchetes, solo lo que distingue a ese dibujo: vale para todos los estados que lo cumplan.
			String[] clave = e.getKey().split("[\\[,\\]]");
			JsonArray a = e.getValue().getAsJsonArray();
			for (BlockState b : Boceto.bloque(clave[0]).getBlock().getStateDefinition().getPossibleStates()) {
				String estado = "," + BlockStateParser.serialize(b).replace('[', ',').replace(']', ',') + ",";
				if (!Arrays.stream(clave).skip(1).allMatch(c -> estado.contains("," + c + ","))) {
					continue;
				}
				MODELOS.put(b, new int[] {a.get(0).getAsInt(), a.get(1).getAsInt() + octavos(b) & 7});
			}
		}
	}

	private MuebleBedrock(BlockState mueble) {
		super(EntityTypes.END_CRYSTAL);
		int[] m = MODELOS.get(Muebles.seco(mueble));
		this.mueble = mueble;
		this.id = new UUID(MARCA, (long) this.getEntityId() << 32 | m[0] << 3 | m[1]);
		this.setOffset(new Vec3(0, -0.5, 0));
		this.setVisibilityPredicate(Adorno::esBedrock);
	}

	/** Si ese mueble tiene aquí su modelo. */
	static boolean hay(BlockState mueble) {
		return MODELOS.containsKey(Muebles.seco(mueble));
	}

	/** Se añade la primera vez que alguien de Bedrock se acerca. */
	public static boolean poner(ElementHolder figura, BlockState mueble) {
		if (!Muebles.conFigura(mueble)) {
			return false;
		}
		if (figura.getElements().stream().noneMatch(e -> e instanceof MuebleBedrock)) {
			figura.addElement(new MuebleBedrock(mueble));
		}
		return true;
	}

	/** Al encenderse, abrirse o juntarse con el de al lado, el mueble pasa a ser otro. */
	public static void cambiar(ElementHolder figura, BlockState mueble) {
		for (VirtualElement e : List.copyOf(figura.getElements())) {
			if (e instanceof MuebleBedrock m && m.mueble != mueble) {
				figura.removeElement(m);
				poner(figura, mueble);
			}
		}
	}

	/** El bloque invisible que ocupa su sitio: con su altura, para subirse a él, y sin choque si es fino, como una cuerda. */
	static BlockState hueco(BlockState mueble) {
		if (mueble.getLightEmission() > 0) {
			return HUECOS[mueble.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).max(Direction.Axis.Y) < 0.75 ? 17 : 18];
		}
		VoxelShape choca = mueble.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
		if (choca.isEmpty() || Math.min(choca.bounds().getXsize(), choca.bounds().getZsize()) < 0.5 && Math.max(choca.bounds().getXsize(), choca.bounds().getZsize()) < 0.75) {
			return HUECOS[0];
		}
		return HUECOS[Math.clamp(Math.round(choca.bounds().maxY * 16), 1, 16)];
	}

	private static int octavos(BlockState mueble) {
		if (BuiltInRegistries.BLOCK.getKey(mueble.getBlock()).getNamespace().equals("casa") && mueble.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
			// Las esquinas de la derecha usan el dibujo de las de la izquierda con un cuarto de vuelta más.
			boolean derecha = mueble.toString().contains("shape=inner_right") || mueble.toString().contains("shape=outer_right");
			return mueble.getValue(BlockStateProperties.HORIZONTAL_FACING).getOpposite().get2DDataValue() * 2 + (derecha ? 2 : 0) & 7;
		}
		for (Property<?> p : mueble.getProperties()) {
			if (p instanceof IntegerProperty n && p.getName().equals("rotation")) {
				return mueble.getValue(n) & 7;
			}
		}
		return 0;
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
