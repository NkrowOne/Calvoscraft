package gg.calvos.craft.juego;

import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;

/**
 * Otro aspecto para armas corrientes: espadas, arcos, mazas… Solo cambia el dibujo; no tienen habilidad. Se compran una vez.
 * El aspecto es del jugador y no del arma: para cada una ({@link Hueco}: la espada de hierro, el arco…) elige uno solo, que se ve en todas las suyas. Quien recoge un arma ajena no se queda con el aspecto.
 * Los escudos fueron aspectos hasta la 2.3; ahora son objetos de verdad ({@link Armas#ESCUDOS}).
 * Los modelos salen de herramientas/generar_aspectos.py y generar_aspectos_material.py; los vende Fausto ({@link Arsenal}).
 */
final class Aspectos {
	static final String TITULO = "Aspectos";
	private static final String MARCA = "calvoscraft_aspecto";
	private static final int NORMAL = 500;

	/** De qué tiene que ser la espada o el pico. */
	enum Material {
		MADERA("madera", "wooden", 0xC98A4E), PIEDRA("piedra", "stone", 0xA9B2C2), COBRE("cobre", "copper", 0xE8894F), HIERRO("hierro", "iron", 0xDCE4F0), ORO("oro", "golden", 0xFFD257), DIAMANTE("diamante", "diamond", 0x62E4E8), NETHERITA("netherita", "netherite", 0xD0707E);

		final String nombre;
		private final String clave;
		final int color;

		Material(String nombre, String clave, int color) {
			this.nombre = nombre;
			this.clave = clave;
			this.color = color;
		}

		boolean es(ItemStack i) {
			Identifier k = BuiltInRegistries.ITEM.getKey(i.getItem());
			return k.getNamespace().equals("minecraft") && k.getPath().startsWith(this.clave + "_");
		}
	}

	/** @param material el único en el que se puede poner, o null si vale para todos */
	record Aspecto(String clave, String nombre, Armas.Tipo tipo, Material material, int precio, String que) {
		Aspecto(String clave, String nombre, Armas.Tipo tipo, int precio, String que) {
			this(clave, nombre, tipo, null, precio, que);
		}

		String modelo() {
			return "calvoscraft:arma/" + this.clave;
		}

		/** Los de un solo material. Los que tienen una versión para cada uno llevan el suyo al final de la clave: katana_hierro. */
		boolean exclusivo() {
			return this.material != null && !this.clave.endsWith("_" + this.material.nombre);
		}

		/** Bedrock no sabe usar estos objetos con otro dibujo. */
		boolean enBedrock() {
			return this.tipo != Armas.Tipo.TRIDENTE && this.tipo != Armas.Tipo.LANZA;
		}
	}

	static final List<Aspecto> TODOS = List.of(
		new Aspecto("larga", "Espada larga", Armas.Tipo.ESPADA, NORMAL, "Hoja recta y guarda dorada."),
		new Aspecto("sable", "Sable", Armas.Tipo.ESPADA, NORMAL, "Hoja curva y guardamano de latón."),
		new Aspecto("ancha", "Espada ancha", Armas.Tipo.ESPADA, NORMAL, "Corta y ancha, con puño de hueso."),
		new Aspecto("katana", "Katana", Armas.Tipo.ESPADA, NORMAL, "Hoja curva y mango trenzado."),
		new Aspecto("ropera", "Espada ropera", Armas.Tipo.ESPADA, NORMAL, "Hoja fina y guarda de lazo."),
		new Aspecto("mandoble", "Mandoble", Armas.Tipo.ESPADA, NORMAL, "Hoja ancha con garfios de parada."),
		new Aspecto("arco_largo", "Arco largo", Armas.Tipo.ARCO, NORMAL, "De tejo, con puntas de asta."),
		new Aspecto("arco_curvo", "Arco recurvo", Armas.Tipo.ARCO, NORMAL, "Lacado en rojo, con anillos dorados."),
		new Aspecto("arco_plata", "Arco de plata", Armas.Tipo.ARCO, NORMAL, "Palas de plata en forma de hoja."),
		new Aspecto("ballesta_caza", "Ballesta de caza", Armas.Tipo.BALLESTA, NORMAL, "Madera oscura y pala de acero."),
		new Aspecto("ballesta_repeticion", "Ballesta de repetición", Armas.Tipo.BALLESTA, NORMAL, "Con cargador y palanca. Dispara como una normal."),
		new Aspecto("tridente", "Tridente de bronce", Armas.Tipo.TRIDENTE, NORMAL, "Tres puntas de bronce y mango de madera."),
		new Aspecto("maza_bridas", "Maza de acero", Armas.Tipo.MAZA, NORMAL, "Cabeza de acero con ocho aletas."),
		new Aspecto("lucero", "Lucero del alba", Armas.Tipo.MAZA, NORMAL, "Bola de acero con pinchos."),
		new Aspecto("lanza", "Lanza con pendón", Armas.Tipo.LANZA, NORMAL, "Con un pendón azul bajo la punta."),
		// Una espada y un pico por material.
		new Aspecto("bosque_espada", "Espada del bosque", Armas.Tipo.ESPADA, Material.MADERA, 1000, "Raíces retorcidas, con savia verde que brilla."),
		new Aspecto("runas_espada", "Espada de las runas", Armas.Tipo.ESPADA, Material.PIEDRA, 1000, "Bloques de piedra que flotan, con runas encendidas."),
		new Aspecto("reloj_espada", "Espada del relojero", Armas.Tipo.ESPADA, Material.COBRE, 2500, "Engranajes a la vista y un reloj en la guarda."),
		new Aspecto("cuervo_espada", "Espada del cuervo", Armas.Tipo.ESPADA, Material.HIERRO, 2500, "Un cuervo de ojos rojos abre las alas en la guarda."),
		new Aspecto("sol_espada", "Espada del faraón", Armas.Tipo.ESPADA, Material.ORO, 6000, "Hoja curva de oro, con un escarabajo alado."),
		new Aspecto("dragon_espada", "Espada del dragón", Armas.Tipo.ESPADA, Material.DIAMANTE, 8000, "Un dragón sujeta la hoja de cristal entre los dientes."),
		new Aspecto("segador_espada", "Espada del segador", Armas.Tipo.ESPADA, Material.NETHERITA, 12000, "Hoja agrietada con luz roja y una calavera con cuernos."),
		new Aspecto("bosque_pico", "Pico del bosque", Armas.Tipo.PICO, Material.MADERA, 1000, "Un arco de raíces con hojas y una seta."),
		new Aspecto("runas_pico", "Pico de las runas", Armas.Tipo.PICO, Material.PIEDRA, 1000, "Piedra grabada, atada con cuerda, y un cristal."),
		new Aspecto("reloj_pico", "Pico del relojero", Armas.Tipo.PICO, Material.COBRE, 2500, "Cobre con manchas verdes y un engranaje en el centro."),
		new Aspecto("cuervo_pico", "Pico del cuervo", Armas.Tipo.PICO, Material.HIERRO, 2500, "La cabeza de un cuervo, con el pico de acero."),
		new Aspecto("sol_pico", "Pico del faraón", Armas.Tipo.PICO, Material.ORO, 6000, "Dos alas de oro y lapislázuli alrededor de un sol."),
		new Aspecto("dragon_pico", "Pico del dragón", Armas.Tipo.PICO, Material.DIAMANTE, 8000, "Un dragón enroscado en el mango, con alas de cristal."),
		new Aspecto("segador_pico", "Pico del segador", Armas.Tipo.PICO, Material.NETHERITA, 12000, "Una calavera, dos hoces y un mango de vértebras.")
	);

	/** Lo que lleva un solo aspecto a la vez: cada espada, cada pico y cada lanza, según su material; los demás, por su tipo. */
	record Hueco(String clave, Armas.Tipo tipo, Material material) {
		boolean es(ItemStack i) {
			return this.tipo.es.test(i) && (this.material == null || this.material.es(i));
		}

		/** «Espada de hierro». */
		String nombre() {
			return this.tipo.nombre + (this.material == null ? "" : " de " + this.material.nombre);
		}

		/** La corriente. */
		Item arma() {
			return this.material == null ? this.tipo.base : BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(this.material.clave + "_" + (this.tipo == Armas.Tipo.ESPADA ? "sword" : this.tipo == Armas.Tipo.PICO ? "pickaxe" : "spear")));
		}

		/** «espadas de hierro». */
		String todas() {
			return this.tipo.nombre.toLowerCase() + "s" + (this.material == null ? "" : " de " + this.material.nombre);
		}

		List<Aspecto> aspectos() {
			return TODOS.stream().filter(a -> a.tipo == this.tipo && (a.material == null || a.material == this.material)).toList();
		}

		/** Sin los exclusivos, que se venden aparte. Puede que no haya ninguno: no todos los diseños existen para todas las armas. */
		List<Aspecto> normales() {
			return this.aspectos().stream().filter(a -> !a.exclusivo()).toList();
		}
	}

	/** Las espadas, los picos y las lanzas, en el orden de los materiales; después, las que no tienen. */
	static final List<Hueco> HUECOS = Stream.concat(
		Stream.of(Armas.Tipo.ESPADA, Armas.Tipo.PICO, Armas.Tipo.LANZA).flatMap(t -> Stream.of(Material.values()).map(m -> new Hueco(t.name().toLowerCase() + "_" + m.nombre, t, m))),
		Stream.of(Armas.Tipo.ARCO, Armas.Tipo.BALLESTA, Armas.Tipo.TRIDENTE, Armas.Tipo.MAZA).map(t -> new Hueco(t.name().toLowerCase(), t, null))).filter(h -> !h.aspectos().isEmpty()).toList();

	private Aspectos() {
	}

	static Hueco hueco(String clave) {
		return HUECOS.stream().filter(h -> h.clave.equals(clave)).findFirst().orElse(null);
	}

	/** El de esa arma, o null si no admite aspectos. */
	static Hueco hueco(ItemStack i) {
		return i.isEmpty() || i.getMaxStackSize() > 1 || Armas.puesto(i) != null ? null : HUECOS.stream().filter(h -> h.es(i)).findFirst().orElse(null);
	}

	/** El que ha elegido para esa arma, o null. */
	static Aspecto elegido(ServerPlayer j, Hueco h) {
		Aspecto a = de(Parcelas.cuenta(j.getUUID()).aspectoPuesto.get(h.clave));
		return a != null && tiene(j, a) && h.aspectos().contains(a) ? a : null;
	}

	static Aspecto de(String clave) {
		return TODOS.stream().filter(a -> a.clave.equals(clave)).findFirst().orElse(null);
	}

	static boolean tiene(ServerPlayer j, Aspecto a) {
		return Parcelas.cuenta(j.getUUID()).aspectos.contains(a.clave);
	}

	// --- En el arma ---------------------------------------------------------------------------------------------------

	/** La marca del arma, o null. Puede ser de un diseño que ya no existe. */
	private static String marca(ItemStack i) {
		CustomData d = i.get(DataComponents.CUSTOM_DATA);
		return d == null ? null : d.copyTag().getString(MARCA).orElse(null);
	}

	/** El que lleva esa arma, o null. El de un diseño de antes es su versión de ese material. */
	private static Aspecto puesto(ItemStack i, Hueco h) {
		String m = marca(i);
		return m != null && repartido(m) ? de(version(m, h.clave)) : de(m);
	}

	/** Hasta la 2.3 valían para cualquier material; ahora hay una versión para cada uno. */
	private static final List<String> DE_ANTES = List.of("larga", "sable", "ancha", "katana", "ropera", "mandoble", "lanza");

	private static boolean repartido(String clave) {
		return DE_ANTES.contains(clave) && de(clave) == null;
	}

	/** «katana» en «espada_hierro»: «katana_hierro». */
	private static String version(String clave, String hueco) {
		return clave + hueco.substring(hueco.indexOf('_'));
	}

	/** Quien compró uno de esos diseños recibe sus siete versiones y conserva el que llevara puesto. */
	private static void repartir(ServerPlayer j) {
		List<String> eran = Parcelas.cuenta(j.getUUID()).aspectos.stream().filter(Aspectos::repartido).toList();
		if (eran.isEmpty()) {
			return;
		}
		Parcelas.cambiar(j.getUUID(), c -> {
			c.aspectos.removeAll(eran);
			for (String k : eran) {
				for (Material m : Material.values()) {
					c.aspectos.add(k + "_" + m.nombre);
				}
			}
			c.aspectoPuesto.replaceAll((h, k) -> eran.contains(k) ? version(k, h) : k);
		});
		for (String k : eran) {
			j.sendSystemMessage(Texto.aviso("&fEl aspecto &e" + de(k + "_hierro").nombre + " &fahora tiene una versión para cada material. Como ya lo habías comprado, las siete son tuyas."));
		}
	}

	/** Los que llevan una anilla del color del material. */
	private static boolean anilla(Aspecto a) {
		return a.material == null && (a.tipo == Armas.Tipo.ESPADA || a.tipo == Armas.Tipo.LANZA);
	}

	private static void poner(ItemStack i, Aspecto a) {
		quitar(i);
		CustomData.update(DataComponents.CUSTOM_DATA, i, t -> t.putString(MARCA, a.clave));
		i.set(DataComponents.ITEM_MODEL, Identifier.parse(a.modelo()));
		if (anilla(a)) {
			Armas.tenirAnilla(i);
		}
	}

	static void quitar(ItemStack i) {
		String m = marca(i);
		if (m == null) {
			return;
		}
		Aspecto a = de(m);
		CustomData.update(DataComponents.CUSTOM_DATA, i, (CompoundTag t) -> t.remove(MARCA));
		Identifier antes = i.getItem().components().get(DataComponents.ITEM_MODEL);
		if (antes == null) {
			i.remove(DataComponents.ITEM_MODEL);
		} else {
			i.set(DataComponents.ITEM_MODEL, antes);
		}
		if (a == null || anilla(a)) {
			i.remove(DataComponents.CUSTOM_MODEL_DATA);
		}
	}

	/** Los escudos ya no llevan aspecto: el que lo tuviera puesto vuelve a ser uno corriente, con sus encantamientos. */
	static void retirarDeEscudo(ItemStack i) {
		CustomData d = i.is(Items.SHIELD) ? i.get(DataComponents.CUSTOM_DATA) : null;
		if (d != null && d.copyTag().contains(MARCA)) {
			CustomData.update(DataComponents.CUSTOM_DATA, i, t -> t.remove(MARCA));
			i.set(DataComponents.ITEM_MODEL, i.getItem().components().get(DataComponents.ITEM_MODEL));
		}
	}

	/** Todas sus armas, con el aspecto que ha elegido para cada una. Las que recoge, compra o recibe de otro jugador, también. */
	static void repasar(ServerPlayer j) {
		repartir(j);
		if (Armas.lleva(j)) {
			for (ItemStack i : j.getInventory()) {
				vestir(j, i);
			}
		}
	}

	private static void vestir(ServerPlayer j, ItemStack i) {
		retirarDeEscudo(i);
		Hueco h = hueco(i);
		if (h == null) {
			return;
		}
		Aspecto lleva = puesto(i, h);
		if (lleva != null && !tiene(j, lleva)) {
			j.sendSystemMessage(Texto.aviso("&fEl aspecto &e" + lleva.nombre + " &fse ha reiniciado: solo lo lleva quien lo compra. Puedes comprarlo en la Armería. ").append(Texto.boton("&e[Ir a la tienda]", "/arsenal", "&fUna flecha te guía hasta Fausto")));
		} else if (lleva != null && h.aspectos().contains(lleva) && !Parcelas.cuenta(j.getUUID()).aspectoPuesto.containsKey(h.clave)) {
			// Hasta la 2.3 se ponía en cada arma: la primera que lo lleva decide.
			Parcelas.cambiar(j.getUUID(), c -> c.aspectoPuesto.put(h.clave, lleva.clave));
		}
		Aspecto toca = elegido(j, h);
		// También si la marca es la de un diseño de antes: el dibujo ya no es el mismo.
		if (!Objects.equals(toca == null ? null : toca.clave, marca(i))) {
			if (toca == null) {
				quitar(i);
			} else {
				poner(i, toca);
			}
		} else if (toca != null && anilla(toca)) {
			Armas.tenirAnilla(i);
		}
	}

	// --- Lo que se hace -----------------------------------------------------------------------------------------------

	/** Cobra y lo pone en esas armas. @return lo que se le contesta */
	static String comprar(ServerPlayer j, Hueco h, Aspecto a) {
		if (tiene(j, a)) {
			return "Ya es tuyo.";
		}
		if (!Parcelas.pagar(j.getUUID(), a.precio, "Aspectos")) {
			return Compras.faltan(j, a.precio);
		}
		Parcelas.cambiar(j.getUUID(), c -> {
			c.aspectos.add(a.clave);
			c.aspectoPuesto.put(h.clave, a.clave);
		});
		repasar(j);
		Compras.hecha(j, a.precio);
		j.sendSystemMessage(Texto.aviso("&fHas comprado un aspecto, no un arma: &e" + a.nombre + "&f. Lo llevan puesto tus " + h.todas() + "."));
		return "Aspecto comprado y puesto.";
	}

	/** Lo pone en lugar del que hubiera o, si ya es el elegido, lo quita. @return lo que se le contesta */
	static String cambiar(ServerPlayer j, Hueco h, Aspecto a) {
		if (!tiene(j, a) || !h.aspectos().contains(a)) {
			return "";
		}
		Aspecto antes = elegido(j, h);
		// Vacío, y no ausente: así consta que no quiere ninguno.
		Parcelas.cambiar(j.getUUID(), c -> c.aspectoPuesto.put(h.clave, antes == a ? "" : a.clave));
		repasar(j);
		j.level().playSound(null, j.blockPosition(), antes == a ? SoundEvents.GRINDSTONE_USE : SoundEvents.SMITHING_TABLE_USE, SoundSource.PLAYERS, 0.6F, 1);
		j.sendSystemMessage(Texto.aviso(antes == a ? "&fAspecto quitado: &e" + a.nombre + "&f. Tus " + h.todas() + " se ven como siempre." : "&fAspecto puesto: &e" + a.nombre + "&f, en tus " + h.todas() + (antes == null ? "." : ", en lugar de &e" + antes.nombre + "&f.")));
		return antes == a ? "Aspecto quitado." : antes == null ? "Aspecto puesto." : "Puesto en lugar de " + antes.nombre + ".";
	}

	/** El botón de quien ya lo tiene. */
	static String queHace(ServerPlayer j, Hueco h, Aspecto a) {
		return (a == elegido(j, h) ? "Quitar de mis " : "Poner en mis ") + h.todas();
	}

	/** Lo que se lee antes de comprarlo, para que nadie crea que es un arma. */
	static String aclara(Hueco h) {
		return "No es un arma: cambia cómo se ven tus " + h.todas() + ".";
	}

	/** El icono de esa arma: con su aspecto, si lleva uno, o como es. */
	static ItemStack icono(ServerPlayer j, Hueco h) {
		Aspecto a = elegido(j, h);
		ItemStack i = a != null ? muestra(a) : new ItemStack(h.arma());
		i.set(DataComponents.ITEM_NAME, Texto.de("&f" + h.nombre() + " &7· " + (a == null ? "Sin aspecto" : "&a" + a.nombre)));
		return i;
	}

	/** Para enseñarlo en un menú. */
	static ItemStack muestra(Aspecto a) {
		ItemStack i = new ItemStack(Items.PAPER);
		i.set(DataComponents.ITEM_MODEL, Identifier.parse(a.modelo()));
		i.set(DataComponents.ITEM_NAME, Texto.de("&f" + a.nombre));
		return i;
	}
}
