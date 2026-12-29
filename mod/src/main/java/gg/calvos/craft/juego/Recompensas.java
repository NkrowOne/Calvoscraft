package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.PaqueteRecursos;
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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.equipment.Equippable;

/**
 * Lo que recibe cada uno por aportar a la Gran Calva: tres premios según las monedas que lleva puestas y, al terminar la obra, otros tres para los que más han aportado.
 * Solo sirven para lucirse. Son personales: se pueden recoger otra vez si se pierden, pero nadie puede vender ni llevar el de otro.
 */
public final class Recompensas {
	/** Lo que llevan escrito los objetos: de quién son. */
	private static final String MARCA = "calvoscraft_premio";
	private static final int CADA = 20;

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

	/** Del más común al más raro: primero los que se consiguen con monedas y después los de la clasificación final. */
	enum Premio {
		TITULO("Título", Rareza.COMUN, 500, 0, "El título «Pelón». Se muestra delante de tu nombre en el chat.", "tu título"),
		CASCO("Casco", Rareza.COMUN, 500, 0, "El casco de la obra. Es decorativo: no protege.", "el casco"),
		BIGOTE("Bigote", Rareza.POCO_COMUN, 1500, 0, "El bigote de oro de la estatua. Es decorativo: no protege.", "el bigote"),
		LAUREL("Laurel", Rareza.RARO, 0, 5, "Corona de oro para los cinco que más aporten a la obra.", ""),
		FIGURA("Figura", Rareza.RARO, 0, 5, "Al terminar la obra, los cinco primeros tendrán su figura en la plaza.", ""),
		MINIATURA("Miniatura", Rareza.EPICO, 0, 3, "La estatua en pequeño para tu parcela. Solo para los tres que más aporten.", "");

		final String nombre;
		final Rareza rareza;
		/** Monedas que hay que haber aportado, o 0 si depende del puesto. */
		final int precio;
		/** Hasta qué puesto se consigue, o 0 si depende de las monedas. */
		final int puestos;
		final String que;
		/** Como se nombra en una frase. */
		final String corto;

		Premio(String nombre, Rareza rareza, int precio, int puestos, String que, String corto) {
			this.nombre = nombre;
			this.rareza = rareza;
			this.precio = precio;
			this.puestos = puestos;
			this.que = que;
			this.corto = corto;
		}
	}

	private Recompensas() {
	}

	/** El puesto que ocupa entre quienes han aportado, desde 1, o 0 si no ha aportado nada. */
	static int puesto(UUID id) {
		List<Map.Entry<UUID, Integer>> l = Parcelas.mecenas(Integer.MAX_VALUE);
		return IntStream.range(0, l.size()).filter(i -> l.get(i).getKey().equals(id)).map(i -> i + 1).findFirst().orElse(0);
	}

	static boolean tiene(UUID id, Premio p) {
		if (p.precio > 0) {
			return Parcelas.cuenta(id).aportado >= p.precio;
		}
		int puesto = puesto(id);
		return Monumento.terminada() && puesto > 0 && puesto <= p.puestos;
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
	static String tras(ServerPlayer j, int puestas) {
		int ahora = Parcelas.cuenta(j.getUUID()).aportado;
		List<String> nuevos = java.util.Arrays.stream(Premio.values()).filter(p -> p.precio > ahora - puestas && p.precio <= ahora).map(p -> p.corto).toList();
		if (!nuevos.isEmpty()) {
			String todos = String.join(" y ", nuevos);
			j.sendSystemMessage(Texto.aviso("&fHas conseguido &e" + todos + "&f. ").append(Texto.boton("&a[Ver mis premios]", "/monedas premios", "&7Los que consigues al aportar a la Gran Calva")));
			return "¡Has conseguido " + todos + "! Abre «Tus premios».";
		}
		Premio p = Monumento.terminada() ? null : siguiente(ahora);
		return "Has aportado " + puestas + " monedas. " + (p == null ? "¡Gracias!" : "Te faltan " + (p.precio - ahora) + " para " + p.corto + ".");
	}

	// --- Los que se llevan puestos ------------------------------------------------------------------------

	/** Quien no ve los modelos propios recibe un casco dorado normal. Ninguno protege. */
	static ItemStack objeto(ServerPlayer j, Premio p) {
		boolean dibujado = PaqueteRecursos.tiene(j);
		ItemStack i = new ItemStack(dibujado ? Items.PAPER : Items.GOLDEN_HELMET);
		String nombre = p == Premio.CASCO ? "Casco de la obra" : p == Premio.BIGOTE ? "Bigote de la Gran Calva" : "Laurel de la Gran Calva";
		i.set(DataComponents.ITEM_NAME, Texto.de(p.rareza.letra + nombre));
		i.set(DataComponents.LORE, new ItemLore(List.of(
			Botonera.linea("&7Premio de &f" + Parcelas.nombre(j.getUUID())), Botonera.linea("&7Por aportar a la Gran Calva"), Botonera.linea("&7Clic derecho para ponértelo")
		)));
		CompoundTag marca = new CompoundTag();
		marca.putString(MARCA, j.getUUID().toString());
		i.set(DataComponents.CUSTOM_DATA, CustomData.of(marca));
		i.set(DataComponents.MAX_STACK_SIZE, 1);
		i.set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
		if (dibujado) {
			i.set(DataComponents.EQUIPPABLE, Equippable.builder(EquipmentSlot.HEAD).setSwappable(true).build());
		} else {
			i.remove(DataComponents.MAX_DAMAGE);
			i.remove(DataComponents.DAMAGE);
			i.remove(DataComponents.ENCHANTABLE);
		}
		if (dibujado || j.getUUID().getMostSignificantBits() == 0) {
			// En Bedrock no se dibuja, pero así los demás lo ven como es.
			i.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(CalvosCraft.ID, "obra/" + p.name().toLowerCase(java.util.Locale.ROOT)));
		}
		return i;
	}

	/** De quién es este premio, o null si no es uno. */
	static UUID dueno(ItemStack i) {
		CustomData d = i.get(DataComponents.CUSTOM_DATA);
		String de = d == null ? "" : d.copyTag().getStringOr(MARCA, "");
		return de.isEmpty() ? null : UUID.fromString(de);
	}

	/** Si ya lo lleva encima o puesto. */
	static boolean lleva(ServerPlayer j, Premio p) {
		ItemStack este = objeto(j, p);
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
		if (c.aportado > 0 && t != null && !t.value().equals(c.aspecto)) {
			Parcelas.cambiar(j.getUUID(), x -> {
				x.aspecto = t.value();
				x.firma = t.signature();
			});
		}
	}

	/** @param aspecto en el formato de {@code /summon mannequin} */
	public record Primero(String nombre, String aspecto) {
	}

	/** Los cinco que más han aportado, cuando la obra está terminada. */
	public static List<Primero> primeros() {
		return !Monumento.terminada() ? List.of() : Parcelas.mecenas(Premio.FIGURA.puestos).stream().map(e -> {
			Parcelas.Cuenta c = Parcelas.cuenta(e.getKey());
			String aspecto = c.aspecto == null ? "{texture:\"minecraft:entity/player/wide/steve\",model:\"wide\"}"
				: "{properties:[{name:\"textures\",value:\"" + c.aspecto + "\"" + (c.firma == null ? "" : ",signature:\"" + c.firma + "\"") + "}]}";
			return new Primero(Parcelas.nombre(e.getKey()), aspecto);
		}).toList();
	}
}
