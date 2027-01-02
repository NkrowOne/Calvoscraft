package gg.calvos.craft.ciudad;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import eu.pb4.polymer.core.api.block.PolymerBlock;
import eu.pb4.polymer.virtualentity.api.BlockWithElementHolder;
import eu.pb4.polymer.virtualentity.api.ElementHolder;
import eu.pb4.polymer.virtualentity.api.elements.ItemDisplayElement;
import eu.pb4.polymer.virtualentity.api.elements.SimpleEntityElement;
import gg.calvos.craft.CalvosCraft;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Los carteles de la ciudad: indicadores en los cruces, un pilar con el número en cada parcela y planos con «Estás aquí».
 * El dibujo de la ciudad pone este bloque, que no se ve ni se atraviesa, donde dice senales.json, y de él cuelga el modelo.
 * Todo sale de ahí: qué dice cada uno (herramientas/ciudad/senalizar.py) y cómo es (herramientas/generar_senales.py).
 */
public final class Senales extends Block implements PolymerBlock, BlockWithElementHolder {
	/** Primera mitad del identificador de los que ven los de Bedrock; la otra es el puesto en la lista, desde 1. */
	private static final long MARCA = 0x63616C766F730001L;
	private static final Map<BlockPos, Cartel> SITIOS = new HashMap<>();
	/** Lo que ocupan los planos: no tienen bloques detrás, pero lo que hay al otro lado no se ve. */
	private static final List<AABB> PLANOS = new ArrayList<>();
	/** El barrio que dice el pilar de cada parcela, por su número. */
	private static final Map<Integer, String> BARRIOS = new HashMap<>();

	/**
	 * @param lado del centro del bloque al del cartel
	 * @param centro altura del punto del modelo que cae en la entidad; esta y las demás medidas son las de generar_senales.py
	 * @param girado grados que el modelo lleva de más, y que aquí se deshacen, para que el juego ilumine igual sus cuatro lados
	 * @param tumbado lo mismo, para que lo que mira al frente reciba la luz de arriba
	 */
	private record Cartel(int puesto, String modelo, Vec3 lado, float giro, float centro, float escala, float girado, float tumbado, float lejos) {
	}

	private Senales(Properties p) {
		super(p);
	}

	public static void registrar() {
		ResourceKey<Block> clave = ResourceKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath(CalvosCraft.ID, "senal"));
		Registry.register(BuiltInRegistries.BLOCK, clave, new Senales(BlockBehaviour.Properties.of().setId(clave).noOcclusion().noLootTable().strength(-1, 3600000)));
		JsonArray lista = Boceto.json("senales.json").getAsJsonArray("senales");
		for (int i = 0; i < lista.size(); i++) {
			JsonObject o = lista.get(i).getAsJsonObject();
			BlockPos pos = new BlockPos(o.get("x").getAsInt(), o.get("y").getAsInt(), o.get("z").getAsInt());
			if (o.has("barrio")) {
				BARRIOS.put(o.get("numero").getAsInt(), o.get("barrio").getAsString());
			}
			String modelo = "senal/" + o.get("n").getAsString();
			if (o.has("giro")) {
				boolean aLoAncho = o.get("giro").getAsInt() % 180 == 0;
				PLANOS.add(AABB.ofSize(new Vec3(o.get("cx").getAsDouble(), pos.getY() + 2.7, o.get("cz").getAsDouble()), aLoAncho ? 3.5 : 0.2, 4.4, aLoAncho ? 0.2 : 3.5));
			}
			SITIOS.put(pos, o.has("giro")
				? new Cartel(i + 1, modelo, new Vec3(o.get("cx").getAsDouble() - pos.getX() - 0.5, -0.5, o.get("cz").getAsDouble() - pos.getZ() - 0.5), o.get("giro").getAsFloat(), 2.5F, 2, 0, 46, 1.2F)
				: o.has("hojas")
					? new Cartel(i + 1, modelo, new Vec3(0, -0.5, 0), 0, 2, 2, 46, 0, 1.2F)
					: new Cartel(i + 1, modelo, new Vec3(0, -0.5, 0), 0, 0.75F, 1, 46, 0, 0.7F));
		}
	}

	/** El barrio de esa parcela: norte, sur, este u oeste. */
	public static String barrio(int parcela) {
		return BARRIOS.get(parcela);
	}

	/** Si hay un plano entre esos dos puntos. */
	static boolean tapa(Vec3 de, Vec3 a) {
		for (AABB p : PLANOS) {
			if (p.clip(de, a).isPresent()) {
				return true;
			}
		}
		return false;
	}

	/** Cuál es el que ve un jugador de Bedrock, o 0 si esa entidad no es un cartel. */
	public static int puesto(UUID id) {
		return id.getMostSignificantBits() == MARCA ? (int) id.getLeastSignificantBits() : 0;
	}

	public static int cuantos() {
		return SITIOS.size();
	}

	@Override
	public BlockState getPolymerBlockState(BlockState estado, PacketContext quien) {
		return Blocks.BARRIER.defaultBlockState();
	}

	/** Lo que dice el panel superior al mirarlo. */
	@Override
	public MutableComponent getName() {
		return Component.literal("Cartel de la ciudad");
	}

	@Override
	public ElementHolder createElementHolder(ServerLevel nivel, BlockPos pos, BlockState estado) {
		Cartel c = SITIOS.get(pos);
		if (c == null) {
			return null;
		}
		ElementHolder h = new ElementHolder();
		h.addElement(new Modelo(c));
		h.addElement(new Ancla(c));
		return h;
	}

	/** El de Java, para quien tiene los gráficos. */
	private static final class Modelo extends ItemDisplayElement {
		Modelo(Cartel c) {
			ItemStack i = new ItemStack(Items.PAPER);
			i.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(CalvosCraft.ID, c.modelo));
			this.setItem(i);
			this.setOffset(c.lado.add(0, c.centro, 0));
			this.setScale(new Vector3f(c.escala));
			// El frente de un modelo mira al lado contrario que su entidad.
			this.setYaw((c.giro + 180 + c.girado) % 360);
			if (c.tumbado != 0) {
				this.setLeftRotation(new Quaternionf().rotateX((float) Math.toRadians(-c.tumbado)));
			}
			this.setViewRange(c.lejos);
			this.setVisibilityPredicate(Adorno::conGraficos);
		}
	}

	/** El de Bedrock: como en {@link NoriaBedrock}, un cristal del End que {@link gg.calvos.craft.red.ExtensionGeyser} cambia por el cartel. */
	private static final class Ancla extends SimpleEntityElement {
		private final UUID id;

		Ancla(Cartel c) {
			super(EntityTypes.END_CRYSTAL);
			this.id = new UUID(MARCA, c.puesto);
			this.setOffset(c.lado);
			this.setVisibilityPredicate(Adorno::esBedrock);
		}

		@Override
		protected Packet<ClientGamePacketListener> createSpawnPacket(ServerPlayer j) {
			Vec3 p = this.getCurrentPos();
			return new ClientboundAddEntityPacket(this.getEntityId(), this.id, p.x, p.y, p.z, 0, 0, EntityTypes.END_CRYSTAL, 0, Vec3.ZERO, 0);
		}
	}
}
