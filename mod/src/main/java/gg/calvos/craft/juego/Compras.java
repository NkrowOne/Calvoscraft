package gg.calvos.craft.juego;

import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.PaqueteRecursos;
import gg.calvos.craft.Precio;
import gg.calvos.craft.ciudad.Vecinos;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** Lo que comparten «Mis monedas» y «Mi colección»: el botón grande de abajo, con su precio y su segundo clic, y el de volver. */
abstract class Compras extends Botonera {
	protected static final int CLARO = 0xFFFFFF, SUAVE = 0xA5B4D4, VERDE = 0x7FE09A, ORO = 0xFFD66E;
	/** A partir de aquí, un segundo clic para confirmarlo. En todas las tiendas. */
	static final int CARO = 300;
	/** Lo que se contesta en cualquier menú cuando no cabe. */
	static final String LLENO = "Tu inventario está lleno.";
	/** Pide el color apagado: no hace nada, o quita algo. */
	private static final String APAGADO = "dejar";

	/** Lo que hace el botón de abajo a la derecha. @param dibujo su color: aceptar, entregar o dejar */
	protected record Orden(String dibujo, String texto, Item icono, Runnable accion) {
	}

	/** Ya ha hecho un clic en comprar. */
	protected boolean seguro;

	Compras(int id, Inventory inventario, ServerPlayer j) {
		super(id, inventario, j);
	}

	// --- Lo que se contesta y lo que suena al comprar, igual en todas las tiendas --------------------------------------

	private static final SoundEvent MONEDAS = propio("compra"), NUDILLOS = propio("falta");

	private static SoundEvent propio(String cual) {
		return SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "tienda." + cual));
	}

	/**
	 * Lo que se oye al comprar, unas monedas sobre el mostrador, o cuando no se puede, dos golpes de nudillos. Solo lo oye quien compra; ninguno es una nota, que en Musicalvos se confundiría con un instrumento.
	 * Quien juega sin los gráficos del servidor oye en su lugar a un aldeano.
	 */
	static void sonar(ServerPlayer j, boolean bien) {
		Vecinos.atiende(j, false, bien ? j.getRandom().nextBoolean() ? "aplaude" : "salta" : "encoge");
		if (PaqueteRecursos.tiene(j) || Bedrock.es(j)) {
			Misiones.sonar(j, bien ? MONEDAS : NUDILLOS, 0.8F, 0.96F + 0.08F * j.getRandom().nextFloat());
		} else {
			Misiones.sonar(j, bien ? SoundEvents.VILLAGER_YES : SoundEvents.VILLAGER_NO, 0.6F, bien ? 1.2F : 1);
		}
	}

	/** Lo que dice el botón de algo que se paga: «Comprar» y, aparte, su precio ({@link Precio#boton}). Así en todo el juego. */
	static String rotulo(String que, int precio) {
		return Precio.boton(que, "¤" + Texto.numero(precio));
	}

	/** El de algo por lo que se cobra: «Entregar» y, aparte, lo que se gana. */
	static String cobro(String que, int monedas) {
		return Precio.boton(que, "+¤" + Texto.numero(monedas));
	}

	/** «Te faltan ¤20», sin punto: para los botones. */
	static String leFaltan(ServerPlayer j, int precio) {
		int falta = precio - Parcelas.cuenta(j.getUUID()).monedas;
		return (falta == 1 ? "Te falta ¤" : "Te faltan ¤") + Texto.numero(falta);
	}

	/** Lo que se contesta a quien intenta pagar sin tener bastante, con su sonido. */
	static String faltan(ServerPlayer j, int precio) {
		sonar(j, false);
		return leFaltan(j, precio) + ".";
	}

	/** Lo mismo en el chat, para lo que se paga fuera de un menú. */
	static void decirFaltan(ServerPlayer j, int precio) {
		j.sendSystemMessage(Texto.aviso("&c" + faltan(j, precio).replace("¤", "&e¤").replace(".", "&c. ")).append(Texto.boton("&e[Cómo conseguir monedas]", "/monedas ganar", "&7Todas las formas")));
	}

	/** Lo que se lee arriba mientras el botón de algo caro espera el segundo clic. */
	static String quedaran(ServerPlayer j, int precio) {
		int quedan = Parcelas.cuenta(j.getUUID()).monedas - precio;
		return quedan == 0 ? "Te quedarás sin monedas." : (quedan == 1 ? "Te quedará ¤" : "Te quedarán ¤") + Texto.numero(quedan) + ".";
	}

	/** Lo que se contesta a quien no tiene sitio, con su sonido. */
	static String lleno(ServerPlayer j) {
		sonar(j, false);
		return LLENO;
	}

	/** Lo que se contesta al comprar, con su sonido. */
	static String hecha(ServerPlayer j, int precio) {
		sonar(j, true);
		return "Compra realizada por ¤" + Texto.numero(precio) + ".";
	}

	/** El título de una tienda donde no se dibuja: su nombre y las monedas que tiene. */
	static Component titulo(ServerPlayer j, String tienda) {
		return Texto.de("&0&l" + tienda + " &8· &0¤" + Texto.numero(Parcelas.cuenta(j.getUUID()).monedas));
	}

	// --- El menú --------------------------------------------------------------------------------------------------------

	/** Lo que se lee arriba mientras no se haga nada. */
	protected abstract String saludo();

	protected final int saldo() {
		return Parcelas.cuenta(this.jugador.getUUID()).monedas;
	}

	protected final void sonar(boolean bien) {
		sonar(this.jugador, bien);
	}

	/** Comprueba el saldo y pide el segundo clic si es caro. */
	protected final Orden compra(String texto, int precio, String pregunta, Runnable hacer) {
		if (precio > this.saldo()) {
			return new Orden(APAGADO, leFaltan(this.jugador, precio), Items.BARRIER, () -> this.contestar(faltan(this.jugador, precio)));
		}
		if (precio < CARO || this.seguro) {
			return new Orden(this.seguro ? "entregar" : "aceptar", this.seguro ? this.confirma("¤" + Texto.numero(precio)) : texto, Items.EMERALD, () -> {
				this.seguro = false;
				hacer.run();
			});
		}
		return new Orden("aceptar", texto, Items.GOLD_INGOT, () -> {
			this.seguro = true;
			this.contestar(pregunta);
		});
	}

	/** Solo informa. */
	protected final Orden nada(String texto) {
		return new Orden(APAGADO, texto, Items.PAPER, () -> this.contestar(this.saludo()));
	}

	protected final MutableComponent dibujar(Orden o) {
		return Pie.principal(this.entero(), o.dibujo, o.texto, this.tono());
	}

	/** El pie entero: salir y lo principal. */
	protected final MutableComponent pie(Orden o) {
		return this.pieSalir().append(this.dibujar(o));
	}

	protected final void abajo(Supplier<Orden> orden) {
		this.boton(this.pie(), 3, 1, this.iconoSalir(), x -> this.salir());
		Orden o = orden.get();
		if (this.tactil && o.icono == Items.PAPER) {
			// En una lista, lo que no hace nada se lee arriba: no parece un botón.
			if (!o.texto.isEmpty()) {
				this.poner(51, icono(Items.PAPER, "&e" + o.texto));
			}
			return;
		}
		this.boton(this.pie() + 3, 6, 1, icono(this.tactil || o.dibujo.equals(APAGADO) || o.dibujo.equals("seguro") ? o.icono : Items.DYE.pick(DyeColor.LIME), "&f&l" + o.texto), x -> o.accion.run());
	}

	/** En Bedrock, lo de comprar o ponerse va arriba: al elegir algo, la lista vuelve al principio. */
	@Override
	protected int primero() {
		return 51;
	}

	@Override
	protected void soltar() {
		this.seguro = false;
	}

	@Override
	protected String alVolver() {
		return this.saludo();
	}

	@Override
	protected void decir(String frase) {
		this.jugador.sendSystemMessage(Texto.aviso("&f" + frase));
	}
}
