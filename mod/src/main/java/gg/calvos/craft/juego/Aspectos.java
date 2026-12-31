package gg.calvos.craft.juego;

import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;

/**
 * Otro aspecto para armas corrientes: escudos, espadas, arcos… Solo cambia el dibujo; no tienen habilidad. Se compran una vez y se ponen gratis en cuantas armas propias se quiera.
 * Hay además una espada y un pico para cada material, que solo se consiguen con {@link Cupones}. Lo pagado con cupones no lo luce nadie más: si el arma cambia de manos, vuelve a verse como siempre.
 * Los modelos salen de herramientas/generar_aspectos.py y generar_aspectos_cupones.py; los vende Fausto ({@link Arsenal}).
 */
final class Aspectos {
	static final String TITULO = "Aspectos";
	private static final String MARCA = "calvoscraft_aspecto", DUENO = "calvoscraft_aspecto_de";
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

	/** @param material null si vale para todos; @param precio en monedas, o 0 si no se vende por ellas; @param cupones lo mismo, en cupones */
	record Aspecto(String clave, String nombre, Armas.Tipo tipo, Material material, int precio, int cupones, String que) {
		/** Los de siempre: valen para cualquier material y se pagan como se quiera. */
		Aspecto(String clave, String nombre, Armas.Tipo tipo, int precio, String que) {
			this(clave, nombre, tipo, null, precio, precio < 800 ? 1 : 2, que);
		}

		String modelo() {
			return "calvoscraft:arma/" + this.clave;
		}

		boolean vale(ItemStack i) {
			return this.tipo.es.test(i) && (this.material == null || this.material.es(i));
		}

		/** «Espada» o «Espada de hierro». */
		String para() {
			return this.tipo.nombre + (this.material == null ? "" : " de " + this.material.nombre);
		}

		/** Bedrock no sabe usar estos objetos con otro dibujo. */
		boolean enBedrock() {
			return this.tipo != Armas.Tipo.ESCUDO && this.tipo != Armas.Tipo.TRIDENTE && this.tipo != Armas.Tipo.LANZA;
		}
	}

	static final List<Aspecto> TODOS = List.of(
		new Aspecto("rodela", "Rodela", Armas.Tipo.ESCUDO, 550, "Tablas azules y crema con el centro de hierro."),
		new Aspecto("cometa", "Escudo de caballero", Armas.Tipo.ESCUDO, 550, "Cuartelado en rojo y crema, con una cruz dorada."),
		new Aspecto("roble", "Escudo de roble", Armas.Tipo.ESCUDO, 600, "Tablas de roble reforzadas con hierro."),
		new Aspecto("pavesina", "Escudo de torre", Armas.Tipo.ESCUDO, 600, "Alto, de acero, con remaches y dos rendijas."),
		new Aspecto("broquel", "Broquel de bronce", Armas.Tipo.ESCUDO, 650, "Redondo, con una flor en relieve."),
		new Aspecto("adarga", "Adarga", Armas.Tipo.ESCUDO, 650, "Cuero verde con ribete dorado y dos borlas."),
		new Aspecto("creeper", "Escudo del creeper", Armas.Tipo.ESCUDO, 820, "Un creeper asoma la cabeza. No explota."),
		new Aspecto("dragon", "Escudo del dragón", Armas.Tipo.ESCUDO, 1200, "Un dragón rojo asoma con las fauces encendidas."),
		new Aspecto("lobo", "Escudo del lobo", Armas.Tipo.ESCUDO, 1000, "Un lobo de tormenta entre rayos grabados."),
		new Aspecto("tiburon", "Escudo del tiburón", Armas.Tipo.ESCUDO, 1050, "Un tiburón lo atraviesa con la boca abierta."),
		new Aspecto("pirata", "Escudo pirata", Armas.Tipo.ESCUDO, 930, "Una calavera con parche, tricornio y dos sables."),
		new Aspecto("samurai", "Escudo del samurái", Armas.Tipo.ESCUDO, 920, "Casco de media luna y máscara lacada en rojo."),
		new Aspecto("medusa", "Escudo de Medusa", Armas.Tipo.ESCUDO, 1200, "Melena de serpientes y mirada de pocos amigos."),
		new Aspecto("kraken", "Escudo del kraken", Armas.Tipo.ESCUDO, 1150, "Los tentáculos rompen la madera."),
		new Aspecto("faraon", "Escudo del faraón", Armas.Tipo.ESCUDO, 1100, "Máscara de oro, con cobra y ojos encendidos."),
		new Aspecto("minotauro", "Escudo del minotauro", Armas.Tipo.ESCUDO, 1000, "Un toro furioso, con argolla y laberinto grabado."),
		new Aspecto("warden", "Escudo del Warden", Armas.Tipo.ESCUDO, 1000, "Cabeza ciega y almas entre las costillas."),
		new Aspecto("espartano", "Escudo espartano", Armas.Tipo.ESCUDO, 980, "Casco de bronce y penacho rojo."),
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
		new Aspecto("bosque_espada", "Espada del bosque", Armas.Tipo.ESPADA, Material.MADERA, 0, 1, "Raíces retorcidas, con savia verde que brilla."),
		new Aspecto("runas_espada", "Espada de las runas", Armas.Tipo.ESPADA, Material.PIEDRA, 0, 1, "Bloques de piedra que flotan, con runas encendidas."),
		new Aspecto("reloj_espada", "Espada del relojero", Armas.Tipo.ESPADA, Material.COBRE, 0, 2, "Engranajes a la vista y un reloj en la guarda."),
		new Aspecto("cuervo_espada", "Espada del cuervo", Armas.Tipo.ESPADA, Material.HIERRO, 0, 2, "Un cuervo de ojos rojos abre las alas en la guarda."),
		new Aspecto("sol_espada", "Espada del faraón", Armas.Tipo.ESPADA, Material.ORO, 0, 3, "Hoja curva de oro, con un escarabajo alado."),
		new Aspecto("dragon_espada", "Espada del dragón", Armas.Tipo.ESPADA, Material.DIAMANTE, 0, 4, "Un dragón sujeta la hoja de cristal entre los dientes."),
		new Aspecto("segador_espada", "Espada del segador", Armas.Tipo.ESPADA, Material.NETHERITA, 0, 5, "Hoja agrietada con luz roja y una calavera con cuernos."),
		new Aspecto("bosque_pico", "Pico del bosque", Armas.Tipo.PICO, Material.MADERA, 0, 1, "Un arco de raíces con hojas y una seta."),
		new Aspecto("runas_pico", "Pico de las runas", Armas.Tipo.PICO, Material.PIEDRA, 0, 1, "Piedra grabada, atada con cuerda, y un cristal."),
		new Aspecto("reloj_pico", "Pico del relojero", Armas.Tipo.PICO, Material.COBRE, 0, 2, "Cobre con manchas verdes y un engranaje en el centro."),
		new Aspecto("cuervo_pico", "Pico del cuervo", Armas.Tipo.PICO, Material.HIERRO, 0, 2, "La cabeza de un cuervo, con el pico de acero."),
		new Aspecto("sol_pico", "Pico del faraón", Armas.Tipo.PICO, Material.ORO, 0, 3, "Dos alas de oro y lapislázuli alrededor de un sol."),
		new Aspecto("dragon_pico", "Pico del dragón", Armas.Tipo.PICO, Material.DIAMANTE, 0, 4, "Un dragón enroscado en el mango, con alas de cristal."),
		new Aspecto("segador_pico", "Pico del segador", Armas.Tipo.PICO, Material.NETHERITA, 0, 5, "Una calavera, dos hoces y un mango de vértebras.")
	);

	private Aspectos() {
	}

	static Aspecto de(String clave) {
		return TODOS.stream().filter(a -> a.clave.equals(clave)).findFirst().orElse(null);
	}

	static boolean tiene(ServerPlayer j, Aspecto a) {
		return tiene(j.getUUID(), a);
	}

	private static boolean tiene(UUID id, Aspecto a) {
		return Parcelas.cuenta(id).aspectos.contains(a.clave);
	}

	/** Los que se le enseñan: los de cupones, cuando puede comprarlos o ya tiene alguno. */
	static List<Aspecto> visibles(ServerPlayer j) {
		boolean todos = Cupones.ve(j) || TODOS.stream().anyMatch(a -> a.precio == 0 && tiene(j, a));
		return todos ? TODOS : TODOS.stream().filter(a -> a.precio > 0).toList();
	}

	// --- En el arma ---------------------------------------------------------------------------------------------------

	static Aspecto puesto(ItemStack i) {
		CustomData d = i.get(DataComponents.CUSTOM_DATA);
		return d == null ? null : de(d.copyTag().getString(MARCA).orElse(null));
	}

	/** Los que llevan una anilla del color del material. */
	private static boolean anilla(Aspecto a) {
		return a.material == null && (a.tipo == Armas.Tipo.ESPADA || a.tipo == Armas.Tipo.LANZA);
	}

	private static void poner(ServerPlayer j, ItemStack i, Aspecto a) {
		quitar(i);
		boolean pagado = Cupones.pagado(j.getUUID(), a.clave);
		CustomData.update(DataComponents.CUSTOM_DATA, i, t -> {
			t.putString(MARCA, a.clave);
			if (pagado) {
				t.putString(DUENO, j.getUUID().toString());
			}
		});
		i.set(DataComponents.ITEM_MODEL, Identifier.parse(a.modelo()));
		if (anilla(a)) {
			Armas.tenirAnilla(i);
		}
	}

	static void quitar(ItemStack i) {
		Aspecto a = puesto(i);
		if (a == null) {
			return;
		}
		CustomData.update(DataComponents.CUSTOM_DATA, i, (CompoundTag t) -> {
			t.remove(MARCA);
			t.remove(DUENO);
		});
		Identifier antes = i.getItem().components().get(DataComponents.ITEM_MODEL);
		if (antes == null) {
			i.remove(DataComponents.ITEM_MODEL);
		} else {
			i.set(DataComponents.ITEM_MODEL, antes);
		}
		if (anilla(a)) {
			i.remove(DataComponents.CUSTOM_MODEL_DATA);
		}
	}

	/** El de quien lo pagó con cupones, o null si puede llevarlo cualquiera. */
	private static UUID dueno(ItemStack i) {
		CustomData d = i.get(DataComponents.CUSTOM_DATA);
		String quien = d == null ? null : d.copyTag().getString(DUENO).orElse(null);
		return quien == null ? null : UUID.fromString(quien);
	}

	/** Antes de que el arma pase a otro. */
	static ItemStack sinDueno(ItemStack i) {
		if (dueno(i) != null) {
			quitar(i);
		}
		return i;
	}

	/** Lo que lleva en la mano: si la han mejorado en la mesa de herrería, cambia el color de la anilla o el aspecto deja de valer. */
	static void repasar(ServerPlayer j, ItemStack i) {
		Aspecto a = puesto(i);
		if (a == null) {
			return;
		}
		UUID suyo = dueno(i);
		if (suyo != null && (!suyo.equals(j.getUUID()) || !tiene(suyo, a))) {
			quitar(i);
		} else if (!a.vale(i)) {
			quitar(i);
			j.sendSystemMessage(Texto.aviso("&fEl aspecto &e" + a.nombre + " &fsolo se puede poner en " + una(a) + ", así que se ha quitado. Sigue siendo tuyo."));
		} else if (anilla(a)) {
			Armas.tenirAnilla(i);
		}
	}

	/** El arma que puede llevarlo de las que tiene en las manos, o vacío. */
	private static ItemStack arma(ServerPlayer j, Aspecto a) {
		return Stream.of(InteractionHand.values()).map(j::getItemInHand).filter(i -> a.vale(i) && Armas.puesto(i) == null).findFirst().orElse(ItemStack.EMPTY);
	}

	private static String una(Aspecto a) {
		String n = a.para().toLowerCase();
		return (a.tipo.nombre.endsWith("a") ? "una " : "un ") + n;
	}

	/** Los que puede llevar, de los que se le enseñan. */
	static List<Aspecto> para(ServerPlayer j, ItemStack i) {
		return i.isEmpty() || Armas.puesto(i) != null ? List.of() : visibles(j).stream().filter(a -> a.vale(i)).toList();
	}

	static boolean lleva(ServerPlayer j, Aspecto a) {
		return a == puesto(arma(j, a));
	}

	// --- Lo que se hace -----------------------------------------------------------------------------------------------

	/** Cobra y lo pone, si lleva dónde. @return lo que se le contesta */
	static String comprar(ServerPlayer j, Aspecto a) {
		if (tiene(j, a)) {
			return "Ya es tuyo.";
		}
		if (a.precio == 0) {
			return "Solo se consigue con cupones.";
		}
		if (!Parcelas.pagar(j.getUUID(), a.precio, "Aspectos")) {
			return "Te faltan ¤" + Texto.numero(a.precio - Parcelas.cuenta(j.getUUID()).monedas) + ".";
		}
		Parcelas.cambiar(j.getUUID(), c -> c.aspectos.add(a.clave));
		j.level().playSound(null, j.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.5F, 1.2F);
		return "Compra realizada.";
	}

	/** Lo pone o, si ya lo lleva, lo quita. @return lo que se le contesta */
	static String cambiar(ServerPlayer j, Aspecto a) {
		ItemStack i = arma(j, a);
		if (!tiene(j, a) || i.isEmpty()) {
			return "Sostén " + una(a) + " en la mano.";
		}
		boolean lleva = a == puesto(i);
		if (lleva) {
			quitar(i);
		} else {
			poner(j, i, a);
		}
		Mercado.asentar(j);
		j.level().playSound(null, j.blockPosition(), lleva ? SoundEvents.GRINDSTONE_USE : SoundEvents.SMITHING_TABLE_USE, SoundSource.PLAYERS, 0.6F, 1);
		return lleva ? "Aspecto quitado." : "Aspecto puesto.";
	}

	/** El botón de quien ya lo tiene. */
	static String queHace(ServerPlayer j, Aspecto a) {
		ItemStack i = arma(j, a);
		return i.isEmpty() ? "Sostén " + una(a) + " para ponerlo" : (a == puesto(i) ? "Quitarlo de mi " : "Ponerlo en mi ") + a.tipo.nombre.toLowerCase();
	}

	static boolean puede(ServerPlayer j, Aspecto a) {
		return !arma(j, a).isEmpty();
	}

	/** Para enseñarlo en un menú. */
	static ItemStack muestra(Aspecto a) {
		ItemStack i = new ItemStack(Items.PAPER);
		i.set(DataComponents.ITEM_MODEL, Identifier.parse(a.modelo()));
		i.set(DataComponents.ITEM_NAME, Texto.de("&f" + a.nombre));
		return i;
	}
}
