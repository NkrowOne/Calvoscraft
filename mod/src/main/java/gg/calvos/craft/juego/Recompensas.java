package gg.calvos.craft.juego;

import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.PaqueteRecursos;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.equipment.Equippable;

/**
 * Lo que recibe cada uno por aportar a las obras de la ciudad. En cada una (ver Monumento), tres premios según las monedas que lleva puestas y, al terminar la obra, otros tres para los que más han aportado.
 * Solo sirven para lucirse. Son personales: se pueden recoger otra vez si se pierden, pero nadie puede vender ni llevar el de otro.
 */
public final class Recompensas {
	/** Lo que llevan escrito los objetos: de quién son. */
	private static final String MARCA = "calvoscraft_premio";
	private static final int CADA = 20;
	/** Lo que hay que haber aportado a una obra para los premios por puesto (ver {@link Monumento#minimo}). */
	static final int MINIMO = 1500;

	/** Con los colores que usa Minecraft para sus objetos. */
	enum Rareza {
		COMUN("&f", 0xFFFFFF), POCO_COMUN("&e", 0xFFD66E), RARO("&b", 0x77D6FF), EPICO("&d", 0xC79BFF);

		/** En los objetos y en los menús sin dibujo. */
		final String letra;
		/** En el menú dibujado. */
		final int color;

		Rareza(String letra, int color) {
			this.letra = letra;
			this.color = color;
		}
	}

	/**
	 * Lo que se lleva en la cabeza.
	 * @param nombre el del menú; @param completo el del objeto; @param modelo el de herramientas/generar_recompensas.py; @param corto como se nombra en una frase; @param icono para el menú sin dibujo
	 */
	record Pieza(String nombre, String completo, String modelo, String corto, String que, Item icono) {
	}

	/** Los de cada obra, del más común al más raro: primero los que se consiguen con monedas y después los de la clasificación final. */
	enum Premio {
		TITULO(-1, Rareza.COMUN, 500, 0, "Título", "", Items.NAME_TAG),
		SENCILLO(0, Rareza.COMUN, 500, 0, null, null, null),
		VISTOSO(1, Rareza.POCO_COMUN, MINIMO, 0, null, null, null),
		CORONA(2, Rareza.RARO, 0, 5, null, null, null),
		FIGURA(-1, Rareza.RARO, 0, 5, "Figura", "Al terminar la obra, los cinco primeros tendrán su figura en la plaza.", Items.ARMOR_STAND),
		MINIATURA(-1, Rareza.EPICO, 0, 3, "Miniatura", "La estatua en pequeño para tu parcela. Solo para los tres que más aporten.", Items.CHISELED_QUARTZ_BLOCK);

		/** Cuál es de lo que se lleva en la cabeza, o -1 si no es de eso. */
		private final int pieza;
		final Rareza rareza;
		/** Monedas que hay que haber aportado, o 0 si depende del puesto. */
		final int precio;
		/** Hasta qué puesto se consigue, o 0 si depende de las monedas. */
		final int puestos;
		private final String nombre, que;
		private final Item icono;

		Premio(int pieza, Rareza rareza, int precio, int puestos, String nombre, String que, Item icono) {
			this.pieza = pieza;
			this.rareza = rareza;
			this.precio = precio;
			this.puestos = puestos;
			this.nombre = nombre;
			this.que = que;
			this.icono = icono;
		}

		Pieza pieza(Monumento m) {
			return this.pieza < 0 ? null : m.piezas.get(this.pieza);
		}

		String nombre(Monumento m) {
			return this.pieza < 0 ? this.nombre : this.pieza(m).nombre;
		}

		String que(Monumento m) {
			return this == TITULO ? "El título «" + m.titulo.nombre() + "». Se muestra junto a tu nombre, en el chat y sobre tu cabeza." : this.pieza < 0 ? this.que : this.pieza(m).que;
		}

		Item icono(Monumento m) {
			return this.pieza < 0 ? this.icono : this.pieza(m).icono;
		}

		/** Como se nombra en una frase. */
		private String corto(Monumento m) {
			return this == TITULO ? "el título «" + m.titulo.nombre() + "»" : this.pieza(m).corto;
		}
	}

	/** El nombre de un modelo de los premios: los de la Gran Calva, que fue la primera, no llevan delante el de su obra. */
	public static String modelo(Monumento m, String cual) {
		return "obra/" + (m == Monumento.CALVA ? "" : m.clave + "_") + cual;
	}

	/** Lo que llevan puesto los cinco primeros en la plaza. */
	public static String corona(Monumento m) {
		return modelo(m, Premio.CORONA.pieza(m).modelo);
	}

	private Recompensas() {
	}

	/** El puesto que ocupa entre quienes han aportado, desde 1, o 0 si no ha aportado nada a esa obra. */
	static int puesto(UUID id, Monumento m) {
		List<Map.Entry<UUID, Integer>> l = Parcelas.mecenas(m, Integer.MAX_VALUE);
		return IntStream.range(0, l.size()).filter(i -> l.get(i).getKey().equals(id)).map(i -> i + 1).findFirst().orElse(0);
	}

	static boolean tiene(UUID id, Monumento m, Premio p) {
		if (p.precio > 0) {
			return Parcelas.aportado(id, m) >= p.precio;
		}
		return premiados(m, p).stream().anyMatch(e -> e.getKey().equals(id));
	}

	/** Quienes reciben un premio por puesto, de más a menos. Es la única cuenta: la usan la colección, las figuras de la plaza y las miniaturas. */
	private static List<Map.Entry<UUID, Integer>> premiados(Monumento m, Premio p) {
		return !m.terminada() ? List.of() : Parcelas.mecenas(m, p.puestos).stream().filter(e -> e.getValue() >= m.minimo()).toList();
	}

	/** El primero que todavía no ha conseguido con sus monedas, o null. */
	private static Premio siguiente(int aportado) {
		for (Premio p : Premio.values()) {
			if (p.precio > aportado) {
				return p;
			}
		}
		return null;
	}

	/** Lo que se le contesta al aportar; si ha conseguido algo, además queda escrito en el chat. */
	static String tras(ServerPlayer j, Monumento m, int puestas) {
		int ahora = Parcelas.aportado(j.getUUID(), m);
		List<String> nuevos = Arrays.stream(Premio.values()).filter(p -> p.precio > ahora - puestas && p.precio <= ahora).map(p -> p.corto(m)).toList();
		if (!nuevos.isEmpty()) {
			String todos = String.join(" y ", nuevos);
			j.sendSystemMessage(Texto.aviso("&fHas conseguido &e" + todos + "&f. ").append(Texto.boton("&a[Ver mis premios]", "/perfil estatuas", "&7Los que consigues al aportar " + m.a())));
			return "¡Has conseguido " + todos + "! Abre «Mis premios».";
		}
		Premio p = m.terminada() ? null : siguiente(ahora);
		return "Has aportado ¤" + puestas + ". " + (p == null ? "¡Gracias!" : "Te faltan " + (p.precio - ahora) + " para " + p.corto(m) + ".");
	}

	// --- Los que se llevan puestos ------------------------------------------------------------------------

	/** Quien no ve los modelos propios recibe un casco dorado normal. Ninguno protege. */
	static ItemStack objeto(ServerPlayer j, Monumento m, Premio p) {
		boolean dibujado = PaqueteRecursos.tiene(j) || Bedrock.es(j);
		ItemStack i = new ItemStack(dibujado ? Items.PAPER : Items.GOLDEN_HELMET);
		Pieza pieza = p.pieza(m);
		i.set(DataComponents.ITEM_NAME, Texto.de(p.rareza.letra + pieza.completo));
		i.set(DataComponents.LORE, new ItemLore(List.of(
			Botonera.linea("&7Premio de &f" + Parcelas.nombre(j.getUUID())), Botonera.linea("&7Por aportar " + m.a()), Botonera.linea("&7Úsalo en la mano para ponértelo")
		)));
		marcar(j, i);
		i.set(DataComponents.MAX_STACK_SIZE, 1);
		i.set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
		if (dibujado) {
			i.set(DataComponents.EQUIPPABLE, Equippable.builder(EquipmentSlot.HEAD).setSwappable(true).build());
			i.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(CalvosCraft.ID, modelo(m, pieza.modelo)));
		} else {
			i.remove(DataComponents.MAX_DAMAGE);
			i.remove(DataComponents.DAMAGE);
			i.remove(DataComponents.ENCHANTABLE);
		}
		return i;
	}

	/**
	 * Algo personal que se lleva en la cabeza. No protege, no se vende y solo lo puede llevar su dueño.
	 * @param nombre con su color delante; @param liso el del gorro de cuero que recibe quien no ve los modelos propios
	 */
	static ItemStack gorro(ServerPlayer j, String nombre, String motivo, String modelo, int liso) {
		boolean dibujado = PaqueteRecursos.tiene(j) || Bedrock.es(j);
		ItemStack i = new ItemStack(dibujado ? Items.PAPER : Items.LEATHER_HELMET);
		i.set(DataComponents.ITEM_NAME, Texto.de(nombre));
		i.set(DataComponents.LORE, new ItemLore(List.of(
			Botonera.linea("&7De &f" + j.getGameProfile().name()), Botonera.linea("&7" + motivo), Botonera.linea("&7Úsalo en la mano para ponértelo")
		)));
		marcar(j, i);
		i.set(DataComponents.MAX_STACK_SIZE, 1);
		i.set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
		if (dibujado) {
			i.set(DataComponents.EQUIPPABLE, Equippable.builder(EquipmentSlot.HEAD).setSwappable(true).build());
			i.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(CalvosCraft.ID, modelo));
		} else {
			i.set(DataComponents.DYED_COLOR, new DyedItemColor(liso));
			i.remove(DataComponents.MAX_DAMAGE);
			i.remove(DataComponents.DAMAGE);
			i.remove(DataComponents.ENCHANTABLE);
		}
		return i;
	}

	/** Lo deja a su nombre: nadie más puede llevarlo ni venderlo. */
	static void marcar(ServerPlayer j, ItemStack i) {
		CompoundTag marca = new CompoundTag();
		marca.putString(MARCA, j.getUUID().toString());
		i.set(DataComponents.CUSTOM_DATA, CustomData.of(marca));
	}

	/** De quién es este premio, o null si no es uno. */
	static UUID dueno(ItemStack i) {
		CustomData d = i.get(DataComponents.CUSTOM_DATA);
		String de = d == null ? "" : d.copyTag().getStringOr(MARCA, "");
		return de.isEmpty() ? null : UUID.fromString(de);
	}

	/** Si ya lo lleva encima o puesto. */
	static boolean lleva(ServerPlayer j, Monumento m, Premio p) {
		ItemStack este = objeto(j, m, p);
		for (int k = 0; k < j.getInventory().getContainerSize(); k++) {
			ItemStack i = j.getInventory().getItem(k);
			if (j.getUUID().equals(dueno(i)) && i.getHoverName().getString().equals(este.getHoverName().getString())) {
				return true;
			}
		}
		return false;
	}

	/** Quien se pone el de otro lo pierde de la cabeza, no del inventario. */
	public static void tick(MinecraftServer servidor) {
		if (servidor.getTickCount() % CADA != 0) {
			return;
		}
		for (ServerPlayer j : servidor.getPlayerList().getPlayers()) {
			ItemStack i = j.getItemBySlot(EquipmentSlot.HEAD);
			if (!i.isEmpty() && Armas.lleva(j)) {
				Coleccion.vincular(j, i);
			}
			UUID de = i.isEmpty() ? null : dueno(i);
			if (de != null && !de.equals(j.getUUID()) && j.isAlive()) {
				j.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
				Baul.entregar(j, i);
				j.sendSystemMessage(Texto.de("&fEste premio es de &6" + Parcelas.nombre(de) + "&f y solo puede llevarlo su dueño"), true);
			}
		}
	}

	// --- Las figuras de la plaza ---------------------------------------------------------------------------

	/** Se guarda el aspecto de quien ha aportado, para que su figura lo tenga aunque no esté conectado. */
	public static void retratar(ServerPlayer j) {
		var t = j.getGameProfile().properties().get("textures").stream().findFirst().orElse(null);
		Parcelas.Cuenta c = Parcelas.cuenta(j.getUUID());
		if (Arrays.stream(Monumento.values()).anyMatch(m -> Parcelas.aportado(j.getUUID(), m) > 0) && t != null && !t.value().equals(c.aspecto)) {
			Parcelas.cambiar(j.getUUID(), x -> {
				x.aspecto = t.value();
				x.firma = t.signature();
			});
		}
	}

	/** @param aspecto en el formato de {@code /summon mannequin} */
	public record Primero(String nombre, String aspecto) {
	}

	/** Quien ganó el último torneo, o null. */
	public static Primero delTorneo() {
		return Marcador.figura();
	}

	/** El de {@link Primero}. Si no se conoce el suyo, el de Steve. */
	static String aspecto(String textura, String firma) {
		return textura == null ? "{texture:\"minecraft:entity/player/wide/steve\",model:\"wide\"}"
			: "{properties:[{name:\"textures\",value:\"" + textura + "\"" + (firma == null ? "" : ",signature:\"" + firma + "\"") + "}]}";
	}

	/** Los que tienen figura en la plaza, cuando la obra está terminada. */
	public static List<Primero> primeros(Monumento m) {
		return premiados(m, Premio.FIGURA).stream().map(e -> {
			Parcelas.Cuenta c = Parcelas.cuenta(e.getKey());
			return new Primero(Parcelas.nombre(e.getKey()), aspecto(c.aspecto, c.firma));
		}).toList();
	}
}
