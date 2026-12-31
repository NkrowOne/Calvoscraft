package gg.calvos.craft.juego;

import java.util.List;
import java.util.stream.Stream;
import net.minecraft.core.component.DataComponents;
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
 * Los modelos salen de herramientas/generar_aspectos.py; los vende Fausto ({@link Arsenal}).
 */
final class Aspectos {
	static final String TITULO = "Aspectos";
	private static final String MARCA = "calvoscraft_aspecto";
	private static final int NORMAL = 500;

	record Aspecto(String clave, String nombre, Armas.Tipo tipo, int precio, String que) {
		String modelo() {
			return "calvoscraft:arma/" + this.clave;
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
		new Aspecto("lanza", "Lanza con pendón", Armas.Tipo.LANZA, NORMAL, "Con un pendón azul bajo la punta.")
	);

	private Aspectos() {
	}

	static Aspecto de(String clave) {
		return TODOS.stream().filter(a -> a.clave.equals(clave)).findFirst().orElse(null);
	}

	static boolean tiene(ServerPlayer j, Aspecto a) {
		return Parcelas.cuenta(j.getUUID()).aspectos.contains(a.clave);
	}

	// --- En el arma ---------------------------------------------------------------------------------------------------

	static Aspecto puesto(ItemStack i) {
		CustomData d = i.get(DataComponents.CUSTOM_DATA);
		return d == null ? null : de(d.copyTag().getString(MARCA).orElse(null));
	}

	/** Los que llevan una anilla del color del material. */
	private static boolean anilla(Aspecto a) {
		return a.tipo == Armas.Tipo.ESPADA || a.tipo == Armas.Tipo.LANZA;
	}

	private static void poner(ItemStack i, Aspecto a) {
		quitar(i);
		CustomData.update(DataComponents.CUSTOM_DATA, i, t -> t.putString(MARCA, a.clave));
		i.set(DataComponents.ITEM_MODEL, Identifier.parse(a.modelo()));
		repasar(i);
	}

	static void quitar(ItemStack i) {
		Aspecto a = puesto(i);
		if (a == null) {
			return;
		}
		CustomData.update(DataComponents.CUSTOM_DATA, i, (CompoundTag t) -> t.remove(MARCA));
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

	/** Si la han mejorado en la mesa de herrería, el color de la anilla cambia. */
	static void repasar(ItemStack i) {
		Aspecto a = puesto(i);
		if (a != null && anilla(a)) {
			Armas.tenirAnilla(i);
		}
	}

	/** El arma que puede llevarlo de las que tiene en las manos, o vacío. */
	private static ItemStack arma(ServerPlayer j, Aspecto a) {
		return Stream.of(InteractionHand.values()).map(j::getItemInHand).filter(i -> a.tipo.es.test(i) && Armas.puesto(i) == null).findFirst().orElse(ItemStack.EMPTY);
	}

	private static String una(Aspecto a) {
		String n = a.tipo.nombre.toLowerCase();
		return (n.endsWith("a") ? "una " : "un ") + n;
	}

	/** Los que puede llevar. */
	static List<Aspecto> para(ItemStack i) {
		return i.isEmpty() || Armas.puesto(i) != null ? List.of() : TODOS.stream().filter(a -> a.tipo.es.test(i)).toList();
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
			poner(i, a);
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
