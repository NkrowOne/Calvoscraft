package gg.calvos.craft.ciudad;

import eu.pb4.polymer.virtualentity.api.ElementHolder;
import eu.pb4.polymer.virtualentity.api.attachment.BlockAwareAttachment;
import eu.pb4.polymer.virtualentity.api.attachment.BlockBoundAttachment;
import eu.pb4.polymer.virtualentity.api.elements.SimpleEntityElement;
import eu.pb4.polymer.virtualentity.api.elements.TextDisplayElement;
import eu.pb4.polymer.virtualentity.api.elements.VirtualElement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Los postes de cartel de PolyDecorations, para Bedrock. En Java sus tablas son modelos flotantes con el texto escrito encima; allí el poste es su valla (Muebles), cada tabla, una figura
 * «cartel» (carteles, en herramientas/generar_bedrock.py), y lo que dicen va encima del poste, una línea por tabla y en el mismo orden: en Bedrock un texto siempre mira al jugador.
 */
public final class CartelBedrock {
	private static final long MARCA = 0xCA17_0006_4341_5254L;
	private static final double CERCA = 16;
	/** Lo que se ha puesto en cada poste que alguien de Bedrock tiene cerca. */
	private static final Map<ElementHolder, Cartel> PUESTOS = Collections.synchronizedMap(new WeakHashMap<>());

	private CartelBedrock() {
	}

	private static final class Cartel {
		final List<VirtualElement> piezas = new ArrayList<>();
		TextDisplayElement texto;
		/** Quiénes lo leen: los que están cerca y no tienen una pared delante. */
		Set<UUID> leen = Set.of();
		final Map<UUID, Integer> vistos = new HashMap<>();
	}

	public static boolean es(BlockState bloque) {
		Identifier id = BuiltInRegistries.BLOCK.getKey(bloque.getBlock());
		return id.getNamespace().equals("polydecorations") && id.getPath().endsWith("_sign_post");
	}

	/** Se añade la primera vez que alguien de Bedrock se acerca. */
	public static boolean poner(ElementHolder figura, BlockAwareAttachment donde) {
		if (!es(donde.getBlockState())) {
			return false;
		}
		if (!PUESTOS.containsKey(figura)) {
			montar(figura, donde.getWorld(), donde.getBlockPos());
		}
		return true;
	}

	/** Si esa pieza es de las que solo son para Java. */
	public static boolean deJava(ElementHolder figura, VirtualElement pieza) {
		Cartel c = PUESTOS.get(figura);
		return c != null && !c.piezas.contains(pieza);
	}

	/** Le han escrito algo, le han dado la vuelta a una tabla o le han puesto otra. */
	public static void cambia(BlockEntity poste) {
		BlockBoundAttachment a = poste.getLevel() instanceof ServerLevel ? BlockBoundAttachment.get(poste.getLevel(), poste.getBlockPos()) : null;
		if (a == null || !PUESTOS.containsKey(a.holder())) {
			return;
		}
		PUESTOS.remove(a.holder()).piezas.forEach(a.holder()::removeElement);
		montar(a.holder(), a.getWorld(), a.getBlockPos());
	}

	private static void montar(ElementHolder figura, ServerLevel nivel, BlockPos donde) {
		Cartel c = new Cartel();
		BlockEntity poste = nivel.getBlockEntity(donde);
		if (poste != null) {
			CompoundTag dato = poste.saveWithoutMetadata(nivel.registryAccess());
			// Un muro es el doble de ancho que una valla.
			double radio = BuiltInRegistries.BLOCK.getKey(poste.getBlockState().getBlock()).getPath().contains("_wall_") ? 0.25 : 0.125;
			MutableComponent lineas = Component.empty();
			for (String cual : List.of("upper", "lower")) {
				dato.getCompound(cual).ifPresent(t -> tabla(c, t, cual.equals("upper") ? 0.25 : -0.25, radio, lineas, nivel));
			}
			if (!lineas.getSiblings().isEmpty()) {
				c.texto = new TextDisplayElement(lineas);
				c.texto.setOffset(new Vec3(0, 0.62, 0));
				c.texto.setVisibilityPredicate(j -> false);
				c.piezas.add(c.texto);
			}
		}
		PUESTOS.put(figura, c);
		c.piezas.forEach(figura::addElement);
	}

	private static void tabla(Cartel c, CompoundTag dato, double alto, double radio, MutableComponent lineas, ServerLevel nivel) {
		int madera = FigurasBedrock.cartel(Identifier.parse(dato.getStringOr("item", "air")).getPath().replace("_sign_post", ""));
		if (madera < 0) {
			return;
		}
		float gira = dato.getFloatOr("yaw", 0);
		double x = Math.sin(Math.toRadians(gira)), z = Math.cos(Math.toRadians(gira));
		// Pegada a la cara del poste, también de lado: la misma cuenta que en Java.
		double sale = Math.hypot(radio, radio * Math.min(Math.abs(x), Math.abs(z))) + 1 / 32.0;
		c.piezas.add(new Tabla(madera, Math.floorMod(Math.round(gira) + (dato.getBooleanOr("flip", false) ? 180 : 0), 360), new Vec3(-x * sale, alto, z * sale)));
		dato.read("text", SignText.CODEC, nivel.registryAccess().createSerializationContext(NbtOps.INSTANCE)).ifPresent(t -> {
			Component dice = t.getMessages(false).getFirst();
			if (!dice.getString().isBlank()) {
				if (!lineas.getSiblings().isEmpty()) {
					lineas.append("\n");
				}
				// El negro de serie no se leería sobre el fondo oscuro que les pone Bedrock.
				lineas.append(Component.empty().append(dice).withColor(t.getColor() == DyeColor.BLACK ? 0xFFFFFF : t.getColor().getTextColor()));
			}
		});
	}

	/** En Bedrock un texto se ve a través de las paredes: solo se manda a quien lo tiene a la vista. */
	static void revisar(ServerLevel nivel) {
		List<Map.Entry<ElementHolder, Cartel>> todos;
		synchronized (PUESTOS) {
			todos = PUESTOS.entrySet().stream().filter(e -> e.getValue().texto != null && e.getKey().getAttachment() != null && e.getKey().getAttachment().getWorld() == nivel).map(e -> Map.entry(e.getKey(), e.getValue())).toList();
		}
		for (Map.Entry<ElementHolder, Cartel> e : todos) {
			Cartel c = e.getValue();
			Set<UUID> ahora = new HashSet<>();
			for (var red : e.getKey().getWatchingPlayers()) {
				UUID quien = red.player.getUUID();
				Vec3 donde = c.texto.getCurrentPos();
				if (Adorno.esBedrock(red.player) && red.player.getEyePosition().distanceToSqr(donde) < CERCA * CERCA) {
					int hasta = TextosBedrock.hasta(red.player, donde, c.vistos.getOrDefault(quien, 0));
					c.vistos.put(quien, hasta);
					if (hasta > 0) {
						ahora.add(quien);
					}
				}
			}
			if (!ahora.equals(c.leen)) {
				c.leen = ahora;
				c.vistos.keySet().retainAll(ahora);
				c.texto.setVisibilityPredicate(j -> ahora.contains(j.getUUID()));
			}
		}
	}

	static FigurasBedrock.Figura de(UUID id) {
		if (id.getMostSignificantBits() != MARCA) {
			return null;
		}
		int dato = (int) id.getLeastSignificantBits();
		return new FigurasBedrock.Figura("cartel", Map.of("cual", (float) (dato >> 9), "giro", (float) (dato & 511)), Map.of());
	}

	/** Como {@link MuebleBedrock}: en su identificador van la madera y el giro, en grados. */
	private static final class Tabla extends SimpleEntityElement {
		private final UUID id;

		private Tabla(int madera, int giro, Vec3 lugar) {
			super(EntityTypes.END_CRYSTAL);
			this.id = new UUID(MARCA, (long) this.getEntityId() << 32 | madera << 9 | giro);
			this.setOffset(lugar);
			this.setVisibilityPredicate(Adorno::esBedrock);
		}

		@Override
		protected Packet<ClientGamePacketListener> createSpawnPacket(ServerPlayer j) {
			Vec3 p = this.getCurrentPos();
			return new ClientboundAddEntityPacket(this.getEntityId(), this.id, p.x, p.y, p.z, 0, 0, EntityTypes.END_CRYSTAL, 0, Vec3.ZERO, 0);
		}
	}
}
