package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** El menú de una mesa del Casino: ocupa también el sitio del inventario, que aquí no se ve. El dibujo sale de herramientas/generar_menu_mesas.py. */
abstract class MenuMesa extends Botonera {
	/** Las fichas: lo que se puede apostar en las mesas y en la carrera. */
	static final int[] FICHAS = {10, 25, 50, 100};
	static final Lamina LAMINA = new Lamina("menu_mesas.json", "mesas");
	protected static final int CLARO = 0xF6EFE2, SUAVE = 0xD9C6B4, ORO = 0xFFD66E, TINTA = 0x3A2408, VERDE = 0x8FE3A4, ROJO = 0xFF9C94;
	/** Con lo que apostó cada uno la última vez, para no tener que elegirlo otra vez. */
	private static final Map<UUID, Integer> ULTIMA = new HashMap<>();

	/** En Bedrock no hay un cofre abierto: el menú que tiene cada uno. Pasado un rato sin tocarlo, no cuenta como abierto. */
	private static final Map<UUID, MenuMesa> EN_LISTA = new HashMap<>();
	private static final int RATO = 15_000;

	private final SimpleContainer abajo = new SimpleContainer(36);
	/** Lo que se está leyendo en la cabecera. */
	protected String frase = "";
	private long visto = System.currentTimeMillis();

	MenuMesa(int id, Inventory inventario, ServerPlayer j) {
		super(id, inventario, j);
		for (int n = 0; n < 36; n++) {
			Slot antes = this.slots.get(HUECOS + n), nuevo = new Slot(this.abajo, antes.getContainerSlot(), antes.x, antes.y);
			nuevo.index = antes.index;
			this.slots.set(HUECOS + n, nuevo);
		}
	}

	@Override
	protected int tono() {
		return Titulos.color("ruleta");
	}

	static void olvidar(UUID id) {
		ULTIMA.remove(id);
		EN_LISTA.remove(id);
		MesaRuleta.olvidar(id);
		VentanaVeintiuna.olvidar(id);
		VentanaCarrera.olvidar(id);
	}

	static void abrir(ServerPlayer j, BiFunction<Integer, Inventory, MenuMesa> crear) {
		MenuMesa m = crear.apply(0, j.getInventory());
		if (m.tactil) {
			EN_LISTA.put(j.getUUID(), m);
			m.contestar(m.frase);
		} else {
			mostrar(j, new SimpleMenuProvider((id, inventario, q) -> crear.apply(id, inventario), m.titulo(m.frase)), m.frase);
		}
	}

	/** El de esa clase que tiene delante el jugador, o null. */
	static <T extends MenuMesa> T de(ServerPlayer j, Class<T> cual) {
		MenuMesa m = Formularios.usa(j) ? EN_LISTA.get(j.getUUID()) : j.containerMenu instanceof MenuMesa q ? q : null;
		return cual.isInstance(m) && m.jugador == j && m.stillValid(j) ? cual.cast(m) : null;
	}

	/** Los de esa clase que hay abiertos ahora. */
	static <T extends MenuMesa> List<T> abiertos(Class<T> cual) {
		return CalvosCraft.servidor().getPlayerList().getPlayers().stream().map(j -> de(j, cual)).filter(Objects::nonNull).toList();
	}

	/** Si se le espera: en Bedrock no se sabe si ha cerrado la lista, así que solo un rato. */
	public final boolean atento() {
		return !this.tactil || System.currentTimeMillis() - this.visto < RATO;
	}

	/** En Bedrock, deja de recibir listas de esta mesa. */
	protected final void dejar() {
		EN_LISTA.remove(this.jugador.getUUID(), this);
	}

	@Override
	protected void alCerrar() {
		this.dejar();
	}

	/** Cuál de las fichas tiene elegida: de 0 a 3. */
	protected final int ficha() {
		return ULTIMA.getOrDefault(this.jugador.getUUID(), 0);
	}

	protected final int apuesta() {
		return FICHAS[this.ficha()];
	}

	protected void elegir(int ficha) {
		ULTIMA.put(this.jugador.getUUID(), ficha);
		this.contestar(this.frase);
	}

	/** Lo mismo, sin volver a dibujar. */
	protected final void elegirSin(int ficha) {
		ULTIMA.put(this.jugador.getUUID(), ficha);
	}

	/** Lo dice arriba y vuelve a dibujar el menú como esté la partida ahora. */
	final void actualizar(String frase) {
		this.frase = frase;
		this.visto = System.currentTimeMillis();
		this.contestar(frase);
	}

	/** Lo mismo, porque ha cambiado algo en la mesa. En Bedrock se cerraría la lista que esté leyendo para abrir otra: solo si tiene que hacer algo. */
	public final void seguir(String frase, boolean importa) {
		if (!this.tactil || importa) {
			this.actualizar(frase);
		} else {
			this.frase = frase;
		}
	}

	/** Sus casillas forman parte del panel. */
	@Override
	protected final boolean inventario() {
		return true;
	}

	@Override
	protected final Consumer<ServerPlayer> propio(int hueco) {
		return this.acciones.get(hueco);
	}

	@Override
	protected void decir(String frase) {
		this.jugador.sendSystemMessage(Texto.de("&f" + frase), true);
	}

	@Override
	protected final void rellenar() {
		this.abajo.clearContent();
		if (this.tactil) {
			this.enLista();
		} else {
			this.casillas();
		}
	}

	/** Los botones del cofre. */
	protected abstract void casillas();

	/** Los de la lista de Bedrock, en el orden en el que van. */
	protected abstract void enLista();

	/**
	 * Un botón en cualquiera de las diez filas: las seis del cofre y las cuatro de donde estaría el inventario.
	 * @param filas cuántas ocupa @param caja lo que mide su dibujo: x, y, ancho y alto
	 */
	protected final void zona(int fila, int filas, int columna, int ancho, ItemStack icono, Consumer<ServerPlayer> accion, double... caja) {
		if (fila < 6) {
			this.boton(fila * 9 + columna, ancho, filas, icono, accion, caja);
			return;
		}
		// La fila de abajo del todo es la primera del inventario.
		int primera = (fila == 9 ? 0 : fila - 5) * 9 + columna, medio = primera + filas / 2 * 9 + ancho / 2;
		for (int n = primera; n < primera + 9 * filas; n++) {
			if ((n - primera) % 9 < ancho && (this.dibujado || n == medio)) {
				ItemStack i = this.dibujado ? marcar(con(fila == 9 ? mudo(icono) : icono.copy(), "nada"), casilla(primera), caja) : icono;
				this.abajo.setItem(n, i);
				this.acciones.put(casilla(n), accion);
			}
		}
	}

	/** Sin nombre: lo que hay en la fila de la mano lo escribe Minecraft encima de ella, y ya se lee en el botón. */
	private static ItemStack mudo(ItemStack icono) {
		ItemStack i = icono.copy();
		i.set(DataComponents.ITEM_NAME, Component.empty());
		return i;
	}

	/** El puesto en el menú de una casilla del inventario: las tres filas de arriba van antes que la de la mano. */
	private static int casilla(int n) {
		return HUECOS + (n < 9 ? 27 + n : n - 9);
	}

	/** Los segundos que quedan: el número que pone el juego en un montón de objetos, sin objeto. Así cambia sin volver a dibujar el menú. */
	final void reloj(int fila, int columna, int segundos) {
		ItemStack i = segundos < 1 ? ItemStack.EMPTY : con(icono(Items.CLOCK, "&f" + (segundos == 1 ? "Queda 1 segundo" : "Quedan " + segundos + " segundos")), "nada");
		if (!i.isEmpty()) {
			i.setCount(Math.min(64, segundos));
		}
		if (fila < 6) {
			this.getContainer().setItem(fila * 9 + columna, i);
		} else {
			this.abajo.setItem((fila == 9 ? 0 : fila - 5) * 9 + columna, i);
		}
	}

	/** Dónde empieza cada ficha para elegir. Los mismos que en generar_menu_mesas.py. */
	protected static final int[] SITIOS = {7, 49, 92, 134};

	/** Las cuatro fichas para elegir. @param y dónde empieza su dibujo @param alto lo que mide */
	protected final void fichas(int fila, int filas, double y, double alto) {
		for (int k = 0; k < FICHAS.length; k++) {
			int cual = k;
			this.zona(fila, filas, 2 * k + k / 3, k == 2 ? 3 : 2, this.iconoFicha(k), x -> this.elegir(cual), SITIOS[k] + 0.4, y, 34.4, alto);
		}
	}

	protected final ItemStack iconoFicha(int k) {
		return icono(new net.minecraft.world.item.Item[] {Items.IRON_NUGGET, Items.GOLD_NUGGET, Items.GOLD_INGOT, Items.GOLD_BLOCK}[k], (k == this.ficha() ? "&a&l" : "&f") + Compras.rotulo("Apostar", FICHAS[k]));
	}

	// --- El dibujo ------------------------------------------------------------------------------------------------------------

	protected static MutableComponent pieza(String cual) {
		return LAMINA.pieza(LAMINA.datos.get(cual).getAsString());
	}

	/** Una pieza de una lista. */
	protected static MutableComponent pieza(String lista, int n) {
		return LAMINA.pieza(LAMINA.datos.getAsJsonArray(lista).get(n).getAsString());
	}

	/** Un dibujo suelto en esa columna; la altura la lleva en su letra. */
	protected static MutableComponent en(String lista, int n, int x, int ancho) {
		return LAMINA.en(LAMINA.datos.getAsJsonArray(lista).get(n).getAsString(), x, ancho, 0xFFFFFF);
	}

	/** Los botones de abajo. @param clase oro, otro o gris @param sitio 0 a la izquierda, 1 en medio, 2 a la derecha y 3 el ancho */
	protected static MutableComponent pie(String clase, int sitio, String texto) {
		double[] c = PIE[sitio];
		double alto = LAMINA.ancho(texto, 7.4) > c[1] - 7 ? 6 : 7.4;
		MutableComponent aparte = Pie.conPrecio(true, c[0], c[1], texto, clase.equals("oro") ? TINTA : CLARO);
		if (aparte != null) {
			return pieza("pie_" + clase, sitio).append(aparte);
		}
		return pieza("pie_" + clase, sitio).append(LAMINA.centrar(alto == 6 ? "mesas_pie_chico" : "mesas_pie", alto, c[0] + c[1] / 2, texto, clase.equals("oro") ? TINTA : clase.equals("gris") ? 0xA99C98 : CLARO));
	}

	/** El de apostar; en gris y con lo que le falta, si no le llegan las monedas. */
	protected final MutableComponent pieApostar(String texto) {
		String faltan = Suerte.faltan(this.jugador, this.apuesta());
		return faltan == null ? pie("oro", 3, texto) : pie("gris", 3, faltan);
	}

	/** Dónde empieza y lo que mide cada botón de abajo: lo mismo que en los demás menús, con los colores del Casino. */
	protected static final double[][] PIE = {{Pie.IZQUIERDA, Pie.CORTO}, {Pie.DERECHA, Pie.CORTO}, {Pie.ULTIMO, Pie.CORTO}, {Pie.DERECHA, Pie.LARGO}};
	protected static final double PIE_Y = 198, PIE_ALTO = Pie.ALTO;

	protected final void alPie(int sitio, ItemStack icono, Consumer<ServerPlayer> accion) {
		this.zona(9, 1, 3 * Math.min(sitio, sitio == 3 ? 1 : 2), sitio == 3 ? 6 : 3, icono, accion, PIE[sitio][0], PIE_Y, PIE[sitio][1], PIE_ALTO);
	}

	protected final MutableComponent cabecera(String figura, String nombre, String frase) {
		return MenuMisiones.cabecera(this.jugador, figura, nombre, frase);
	}

	/** Su juego cree que tiene el inventario vacío: hay que contárselo otra vez. */
	@Override
	public void removed(Player quien) {
		super.removed(quien);
		this.jugador.inventoryMenu.sendAllDataToRemote();
	}
}
