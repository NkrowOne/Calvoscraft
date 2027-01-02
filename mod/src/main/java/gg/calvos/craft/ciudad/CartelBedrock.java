package gg.calvos.craft.ciudad;

import eu.pb4.polymer.virtualentity.api.ElementHolder;
import eu.pb4.polymer.virtualentity.api.attachment.BlockAwareAttachment;
import eu.pb4.polymer.virtualentity.api.attachment.BlockBoundAttachment;
import eu.pb4.polymer.virtualentity.api.elements.SimpleEntityElement;
import eu.pb4.polymer.virtualentity.api.elements.TextDisplayElement;
import eu.pb4.polymer.virtualentity.api.elements.VirtualElement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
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
import org.joml.Vector3f;

/**
 * Los postes de cartel de PolyDecorations, para Bedrock. En Java sus tablas son modelos flotantes con el texto escrito encima; allí el poste es su valla (Muebles), cada tabla, una figura
 * «cartel» (carteles, en herramientas/generar_bedrock.py), y lo que dice, un texto fijo sobre ella, con la letra, el color y el sitio de Java.
 */
public final class CartelBedrock {
	private static final long MARCA = 0xCA17_0006_4341_5254L;
	/** Lo que sobresale el texto de la madera, para que no se confundan. */
	private static final double DELANTE = 0.034;
	/** Lo que se ha puesto en cada poste que alguien de Bedrock tiene cerca. */
	private static final Map<ElementHolder, Cartel> PUESTOS = Collections.synchronizedMap(new WeakHashMap<>());

	private CartelBedrock() {
	}

	private static final class Cartel {
		final List<VirtualElement> piezas = new ArrayList<>();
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
			for (String cual : List.of("upper", "lower")) {
				dato.getCompound(cual).ifPresent(t -> tabla(c, t, cual.equals("upper") ? 0.25 : -0.25, radio, nivel));
			}
		}
		PUESTOS.put(figura, c);
		c.piezas.forEach(figura::addElement);
	}

	private static void tabla(Cartel c, CompoundTag dato, double alto, double radio, ServerLevel nivel) {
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
				TextDisplayElement texto = new TextDisplayElement(Component.empty().append(dice).withColor(color(t)));
				texto.setOffset(new Vec3(-x * (sale + DELANTE), alto - 1 / 32.0, z * (sale + DELANTE)));
				texto.setYaw(gira);
				texto.setScale(new Vector3f(0.5F));
				texto.setBackground(0);
				texto.setViewRange(0.6F);
				texto.setVisibilityPredicate(Adorno::esBedrock);
				c.piezas.add(texto);
			}
		});
	}

	/** El de un cartel de Java: oscuro, salvo que le hayan puesto tinta luminosa. */
	private static int color(SignText t) {
		int vivo = t.getColor().getTextColor();
		if (t.hasGlowingText()) {
			return t.getColor() == DyeColor.BLACK ? 0xF0EBCC : vivo;
		}
		return (int) ((vivo >> 16 & 255) * 0.4) << 16 | (int) ((vivo >> 8 & 255) * 0.4) << 8 | (int) ((vivo & 255) * 0.4);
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
