package gg.calvos.craft.juego;

import gg.calvos.craft.PaqueteRecursos;
import gg.calvos.craft.ciudad.Vecinos;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.ItemLore;

/**
 * «Mi perfil»: el menú del que salen todos los demás del jugador. Dice qué hay pendiente hoy y cuánto ha avanzado, y lleva a las misiones, a los encargos, a
 * «Mi colección» y a los progresos de Minecraft, que aquí se ven con lo que falta y lo que pagan. El dibujo sale de herramientas/generar_menu_coleccion.py.
 */
final class MenuPerfil extends Botonera {
	private static final Lamina LAMINA = MenuColeccion.LAMINA, COMUN = MenuMisiones.LAMINA;
	private static final int TINTE = 0x7E5CC8, CIELO = 0x3F7FC0, CLARO = 0xFFFFFF, SUAVE = 0xA5B4D4, VERDE = 0x7FE09A, ORO = 0xFFD66E, TINTA = 0x3E2608;
	/** Las cuatro filas de casillas de una página de progresos. */
	private static final int CASILLAS = 36;

	/** Las páginas de Minecraft, con el mismo orden que PROGRESOS en el dibujo. */
	private enum Pagina {
		STORY("Supervivencia", Items.IRON_PICKAXE), NETHER("El Nether", Items.BLAZE_POWDER), END("El End", Items.ENDER_EYE), ADVENTURE("Aventura", Items.COMPASS), HUSBANDRY("Granja", Items.WHEAT);

		final String nombre;
		final Item icono;

		Pagina(String nombre, Item icono) {
			this.nombre = nombre;
			this.icono = icono;
		}

		List<AdvancementHolder> logros() {
			return Logros.de(this.name().toLowerCase());
		}
	}

	/**
	 * Una de las cinco líneas.
	 * @param aviso si hay algo que recoger; @param ayuda lo que se lee al pasar el ratón
	 */
	private record Renglon(String nombre, Item icono, String detalle, String cuenta, int van, int todos, boolean aviso, String ayuda, Consumer<ServerPlayer> accion) {
		int color() {
			return this.aviso || this.van >= this.todos ? VERDE : SUAVE;
		}
	}

	private enum Vista {
		INICIO, ENCARGOS, PROGRESOS
	}

	/** Lo que se ve y, en los progresos, cuál de sus páginas está abierta. */
	private Vista vista;
	private Pagina pagina;
	private int hoja;

	private MenuPerfil(int id, Inventory inventario, ServerPlayer j, Vista vista) {
		super(id, inventario, j);
		this.vista = vista;
		this.colocar();
	}

	static void abrir(ServerPlayer j) {
		abrir(j, Vista.INICIO);
	}

	static void encargos(ServerPlayer j) {
		abrir(j, Vista.ENCARGOS);
	}

	static void progresos(ServerPlayer j) {
		abrir(j, Vista.PROGRESOS);
	}

	private static void abrir(ServerPlayer j, Vista vista) {
		// El título se pide antes de crear el cofre: lo escribe uno de prueba, que no se llega a abrir.
		MenuPerfil m = new MenuPerfil(0, j.getInventory(), j, vista);
		mostrar(j, new SimpleMenuProvider((id, inventario, quien) -> new MenuPerfil(id, inventario, j, vista), m.titulo(vista == Vista.ENCARGOS ? m.resumen() : "")), m.resumen());
	}

	/** El botón de volver de la cabecera, en ese sitio. */
	static MutableComponent atras(int x) {
		return LAMINA.en(LAMINA.datos.get("atras").getAsString(), x, 18, CLARO);
	}

	// --- Qué se ve --------------------------------------------------------------------------------------------

	/** Cuánto lleva de lo que se ve; en el principio, el total del jugador: capítulos, piezas y progresos. */
	private int[] total() {
		if (this.vista == Vista.PROGRESOS) {
			List<AdvancementHolder> l = this.pagina != null ? this.pagina.logros() : logros();
			return new int[] {this.hechos(l), l.size()};
		}
		List<Renglon> l = this.principio();
		return new int[] {l.get(0).van + l.get(3).van + l.get(4).van, l.get(0).todos + l.get(3).todos + l.get(4).todos};
	}

	private String resumen() {
		if (this.vista == Vista.ENCARGOS) {
			return this.tactil ? "Encargo de la semana, de " + Vecinos.nombre(Semana.plan().vecino()) + ": «" + Semana.plan().frase() + "»" : Semana.plan().frase();
		}
		int[] t = this.total();
		return t[0] * 100 / t[1] + " % completado: " + de(t[0], t[1]);
	}

	/** Lo mismo, al día: la cabecera de Java ya dice cuánto lleva. */
	private void refrescar() {
		this.contestar(this.tactil || this.vista == Vista.ENCARGOS ? this.resumen() : "");
	}

	private static String de(int van, int todos) {
		return van + " de " + todos;
	}

	private static void aIvy(ServerPlayer j) {
		if (Viajes.enCasa(j)) {
			Seguimiento.buscar(j, "ivy");
		}
	}

	private int hechos(List<AdvancementHolder> l) {
		return (int) l.stream().filter(a -> Logros.tiene(this.jugador, a)).count();
	}

	private static List<AdvancementHolder> logros() {
		List<AdvancementHolder> l = new ArrayList<>();
		for (Pagina p : Pagina.values()) {
			l.addAll(p.logros());
		}
		return l;
	}

	private List<Renglon> principio() {
		ServerPlayer j = this.jugador;
		UUID id = j.getUUID();
		return List.of(this.misiones(id), this.encargos(id), this.regalo(id), this.coleccion(), this.deProgresos());
	}

	private Renglon misiones(UUID id) {
		int van = 0, todos = 0;
		for (String v : Misiones.vecinos()) {
			van += Misiones.hechos(id, v);
			todos += Misiones.historia(v).capitulos.size();
		}
		String activa = Misiones.activa(id);
		boolean lista = activa != null && Misiones.estado(this.jugador, activa) == Misiones.Estado.LISTA;
		String[] marcha = activa == null ? null : MenuMisiones.enMarcha(this.jugador);
		int quedan = Misiones.quedanHoy(id);
		String detalle = lista ? "Vuelve con " + Misiones.historia(activa).corto + " y cobra" : activa != null ? marcha[0] + (marcha[1].isEmpty() ? "" : ": " + marcha[1])
			: van == todos ? "Todas las historias completadas" : quedan == 0 ? "Mañana podrás continuar" : quedan == 1 ? "Hoy te queda un capítulo" : "Hoy te quedan " + quedan + " capítulos";
		return new Renglon("Misiones", Items.WRITABLE_BOOK, detalle, de(van, todos), van, todos, lista, "Las historias de los vecinos: lo pendiente, lo que pagan y cómo llegar", q -> this.irse(MenuMisiones::libreta));
	}

	/** Cuántos van de los cuatro: el de hoy y los tres de la semana. */
	private Renglon encargos(UUID id) {
		Renglon hoy = this.encargo(id);
		boolean cobrado = Encargos.cobrado(id);
		int semana = Semana.hechas(id), van = semana + (cobrado ? 1 : 0), todos = Semana.TAREAS + 1;
		String detalle = hoy.aviso ? hoy.detalle : !cobrado ? "Hoy: " + hoy.detalle : semana < Semana.TAREAS ? "Te quedan " + (Semana.TAREAS - semana) + " de esta semana" : "Completados. Mañana habrá otro";
		if (cobrado && semana == Semana.TAREAS - 1) {
			detalle = "Te queda uno de esta semana";
		}
		return new Renglon("Encargos", Items.TARGET, detalle, de(van, todos), van, todos, hoy.aviso, "El de hoy y los de esta semana", q -> this.ver(Vista.ENCARGOS, null));
	}

	private List<Renglon> deEncargos() {
		UUID id = this.jugador.getUUID();
		List<Renglon> l = new ArrayList<>(List.of(this.encargo(id)));
		for (int i = 0; i < Semana.TAREAS; i++) {
			l.add(this.tarea(id, i));
		}
		int van = Semana.hechas(id), semanas = Parcelas.cuenta(id).semanas;
		long quedan = Economia.semana() + 7 - Economia.hoy();
		String dias = quedan == 1 ? "Termina hoy" : "Quedan " + quedan + " días", titulo = "El título «Currante» se consigue con " + Semana.PARA_TITULO + " semanas completas. Llevas " + semanas + ".";
		boolean toda = van == Semana.TAREAS;
		l.add(new Renglon(
			"Semana completa", Items.NAME_TAG, toda ? "Cobrada. El lunes habrá otra" : dias + " · +" + Semana.EXTRA + " monedas", de(van, Semana.TAREAS), van, Semana.TAREAS, false,
			semanas < Semana.PARA_TITULO ? titulo : "Las tres tareas cambian cada lunes", q -> this.contestar(semanas < Semana.PARA_TITULO ? titulo : "Las tres tareas cambian cada lunes. Llevas " + semanas + " semanas completas.")
		));
		return l;
	}

	private Renglon tarea(UUID id, int i) {
		Semana.Tarea t = Semana.tarea(i);
		Encargos.Encargo e = t.cual();
		int van = Semana.llevo(this.jugador, i);
		boolean hecha = Semana.hecha(id, i);
		return new Renglon(
			e.que(), t.icono(), hecha ? "Cobrada: " + Semana.PAGA + " monedas" : t.pista(), de(van, e.cuanto()) + e.unidad(), van, e.cuanto(), false,
			hecha ? "El lunes habrá otra" : "Paga " + Semana.PAGA + " monedas",
			!hecha && t.ir() != null ? q -> this.irse(t.ir()) : q -> this.contestar(hecha ? "Esta tarea ya está cobrada. El lunes habrá otra." : t.pista() + ". Paga " + Semana.PAGA + " monedas.")
		);
	}

	private Renglon encargo(UUID id) {
		Encargos.Encargo e = Encargos.hoy();
		boolean cobrado = Encargos.cobrado(id);
		int van = cobrado ? e.cuanto() : Encargos.llevo(this.jugador);
		boolean lista = !cobrado && van >= e.cuanto();
		return new Renglon(
			"Encargo de hoy", Items.TARGET, cobrado ? "Completado. Mañana habrá otro" : lista ? "Recoge " + Encargos.PAGA + " monedas con Ivy" : e.que(), de(van, e.cuanto()) + e.unidad(), van, e.cuanto(), lista,
			cobrado ? "Mañana habrá otro" : "Paga " + Encargos.PAGA + " monedas, que se recogen con Ivy en la plaza",
			lista ? q -> this.irse(MenuPerfil::aIvy) : q -> this.contestar(cobrado ? "El encargo de hoy está completado. Mañana habrá otro." : e.que() + " en el mundo salvaje y recoge " + Encargos.PAGA + " monedas con Ivy.")
		);
	}

	private Renglon regalo(UUID id) {
		boolean listo = Economia.pendiente(id);
		int racha = Economia.diaDeRacha(id), dia = (racha - 1) % 7 + 1, van = listo ? dia - 1 : dia;
		return new Renglon(
			"Regalo de hoy", Items.CHEST, listo ? "Recógelo con Ivy, en la plaza" : "Recogido. Vuelve mañana", "Día " + dia + " de 7", van, 7, listo,
			"El séptimo día seguido es el mejor. Llevas " + (listo ? racha - 1 : racha) + (((listo ? racha - 1 : racha) == 1) ? " día seguido" : " días seguidos"),
			listo ? q -> this.irse(MenuPerfil::aIvy) : q -> this.contestar("El regalo de hoy ya está recogido. Vuelve mañana para no perder la racha.")
		);
	}

	private Renglon coleccion() {
		Map<String, Boolean> m = Coleccion.todas(this.jugador);
		int van = (int) m.values().stream().filter(x -> x).count();
		return new Renglon("Mi colección", Items.ARMOR_STAND, "Títulos, gorros, auras y más", de(van, m.size()), van, m.size(), false, "Todo lo que has ganado y comprado, y cómo conseguir lo que falta", q -> this.irse(MenuColeccion::abrir));
	}

	private Renglon deProgresos() {
		List<AdvancementHolder> l = logros();
		int van = this.hechos(l);
		return new Renglon("Progresos", Items.EXPERIENCE_BOTTLE, van == l.size() ? "Todos conseguidos" : "Te faltan " + (l.size() - van) + " por conseguir", de(van, l.size()), van, l.size(), false, "Los progresos de Minecraft y las monedas que paga cada uno", q -> this.ver(Vista.PROGRESOS, null));
	}

	private Renglon pagina(Pagina p) {
		List<AdvancementHolder> l = p.logros();
		int van = this.hechos(l), pagan = l.stream().filter(a -> !Logros.tiene(this.jugador, a)).mapToInt(MenuPerfil::paga).sum();
		return new Renglon(p.nombre, p.icono, van == l.size() ? "Completada" : "Quedan " + Texto.numero(pagan) + " monedas", de(van, l.size()), van, l.size(), false, "Haz clic para ver los que te faltan", q -> this.ver(Vista.PROGRESOS, p));
	}

	private List<Renglon> renglones() {
		if (this.vista != Vista.PROGRESOS) {
			return this.vista == Vista.INICIO ? this.principio() : this.deEncargos();
		}
		List<Renglon> l = new ArrayList<>();
		for (Pagina p : Pagina.values()) {
			l.add(this.pagina(p));
		}
		return l;
	}

	private void ver(Vista vista, Pagina p) {
		this.vista = vista;
		this.pagina = p;
		this.hoja = 0;
		this.refrescar();
	}

	private static DisplayInfo ficha(AdvancementHolder a) {
		return a.value().display().orElseThrow();
	}

	private static int paga(AdvancementHolder a) {
		return Logros.monedas(ficha(a).type());
	}

	/** Los de la página abierta: primero, los que faltan. */
	private List<AdvancementHolder> ordenados() {
		List<AdvancementHolder> l = new ArrayList<>(this.pagina.logros());
		if (this.tactil) {
			// Leídos uno detrás de otro, solo interesan los que faltan.
			l.removeIf(a -> Logros.tiene(this.jugador, a));
		}
		l.sort((a, b) -> Boolean.compare(Logros.tiene(this.jugador, a), Logros.tiene(this.jugador, b)));
		return l;
	}

	private int caben() {
		return this.tactil ? 10 : CASILLAS;
	}

	private int hojas() {
		return Math.max(1, Math.ceilDiv(this.ordenados().size(), this.caben()));
	}

	// --- El dibujo --------------------------------------------------------------------------------------------

	private static int parte(int van, int todos) {
		return van == 0 ? 0 : van >= todos ? 20 : Math.clamp(van * 20 / todos, 1, 19);
	}

	private String nombre() {
		return this.pagina != null ? this.pagina.nombre : this.vista == Vista.PROGRESOS ? "Progresos" : this.vista == Vista.ENCARGOS ? "Encargos" : "Mi perfil";
	}

	@Override
	protected Component titulo(String frase) {
		if (!PaqueteRecursos.tiene(this.jugador)) {
			return Texto.de("&0&l" + this.nombre());
		}
		if (this.vista == Vista.ENCARGOS) {
			String v = Semana.plan().vecino();
			return this.lineas(
				MenuMisiones.cabecera(this.jugador, MenuMisiones.tinte(v), 45, frase, 104).append(COMUN.pieza(COMUN.datos.getAsJsonObject("bustos").get(v).getAsString()))
					.append(COMUN.escribir("mision_nombre", 8.6, 45, "Encargo de " + Misiones.historia(v).corto, CLARO)).append(atras(151))
			);
		}
		int[] total = this.total();
		boolean progresos = this.vista == Vista.PROGRESOS;
		MutableComponent t = MenuMisiones.cabecera(this.jugador, progresos ? CIELO : TINTE, 10, frase).append(COMUN.escribir("mision_grande", 13, 10, this.nombre(), CLARO));
		if (frase.isEmpty()) {
			t.append(COMUN.escribir("mision_frase0", 6.6, 10, this.resumen(), MenuMisiones.SALUDO));
			for (int i = 0; i < 2; i++) {
				t.append(LAMINA.en(LAMINA.datos.getAsJsonArray("barra").get(parte(total[0], total[1])).getAsJsonArray().get(i).getAsString(), 10 + 63 * i, 63, CLARO));
			}
		}
		if (progresos) {
			t.append(atras(151));
		}
		return this.pagina != null ? this.casillas(t) : this.lineas(t);
	}

	private Component lineas(MutableComponent t) {
		boolean encargos = this.vista == Vista.ENCARGOS;
		// Los encargos llevan su objeto delante, que ocupa algo más que un icono dibujado.
		int x = encargos ? 29 : 24;
		t.append(LAMINA.pieza(LAMINA.datos.get(encargos ? "encargos" : this.vista == Vista.PROGRESOS ? "progresos" : "perfil").getAsString()));
		List<Renglon> filas = this.renglones();
		for (int i = 0; i < filas.size(); i++) {
			Renglon r = filas.get(i);
			if (encargos) {
				t.append(LAMINA.escribir("coleccion_renglon" + i, 6.8, x, r.nombre, CLARO));
			}
			t.append(LAMINA.escribir("coleccion_detalle" + i, 5.6, x, MenuColeccion.recortar(r.detalle, 5.6, 115 - x), r.color()))
				.append(LAMINA.escribir("coleccion_cuenta" + i, 5.8, 160 - LAMINA.ancho(r.cuenta, 5.8), r.cuenta, r.van >= r.todos ? VERDE : ORO))
				.append(LAMINA.en(LAMINA.datos.getAsJsonArray("barras").get(i).getAsJsonArray().get(parte(r.van, r.todos)).getAsString(), 118, 42, CLARO));
			if (r.aviso) {
				t.append(LAMINA.en(LAMINA.datos.getAsJsonArray("avisos").get(i).getAsString(), 15, 8, CLARO));
			}
		}
		return t;
	}

	private Component casillas(MutableComponent t) {
		List<AdvancementHolder> l = this.ordenados();
		for (int i = 0; i < CASILLAS && this.hoja * CASILLAS + i < l.size(); i++) {
			boolean suyo = Logros.tiene(this.jugador, l.get(this.hoja * CASILLAS + i));
			t.append(LAMINA.en(LAMINA.datos.getAsJsonArray("logros").get(i / 9).getAsJsonArray().get(suyo ? 1 : 0).getAsString(), 7 + i % 9 * 18, 18, CLARO));
		}
		boolean mas = this.hojas() > 1;
		return t.append(MenuMonedas.volver()).append(COMUN.pieza(COMUN.datos.getAsJsonObject("botones").get(mas ? "aceptar" : "dejar").getAsString()))
			.append(COMUN.centrar("mision_boton", 8, 116.2, this.abajo(), mas ? TINTA : SUAVE));
	}

	/** Lo que dice el botón de abajo de una página. */
	private String abajo() {
		int faltan = (int) this.pagina.logros().stream().filter(a -> !Logros.tiene(this.jugador, a)).count();
		return this.hojas() > 1 ? this.hoja + 1 < this.hojas() ? "Ver más" : "Ver los primeros" : faltan == 0 ? "Todos conseguidos" : faltan == 1 ? "Te falta uno" : "Te faltan " + faltan;
	}

	// --- Los botones --------------------------------------------------------------------------------------------

	private ItemStack objeto(AdvancementHolder a) {
		DisplayInfo f = ficha(a);
		boolean suyo = Logros.tiene(this.jugador, a), secreto = f.hidden() && !suyo;
		ItemStack i = secreto ? new ItemStack(Items.ENDER_CHEST) : f.icon().create();
		i.set(DataComponents.ITEM_NAME, Texto.de(suyo ? "&a✔ " : "&e").append(secreto ? Component.literal("Progreso secreto") : f.title()));
		List<Component> l = new ArrayList<>();
		l.add(Botonera.linea(suyo ? "&aConseguido" : "&f+" + paga(a) + " monedas"));
		l.add(secreto ? Botonera.linea("&7Descúbrelo jugando.") : Botonera.linea("&7").copy().append(f.description()));
		i.set(DataComponents.LORE, new ItemLore(l));
		i.set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
		return i;
	}

	@Override
	protected String imagen(int hueco) {
		return this.vista != Vista.INICIO || hueco < 20 || hueco > 24 ? null : "ui/calvos/icono_" + List.of("misiones", "encargo", "regalo", "coleccion", "progresos").get(hueco - 20);
	}

	@Override
	protected void rellenar() {
		if (this.vista != Vista.INICIO && this.pagina == null) {
			this.boton(this.dibujado ? 8 : 45, 1, 1, icono(Items.ARROW, "&fVolver"), x -> this.ver(Vista.INICIO, null));
		}
		if (this.pagina == null) {
			List<Renglon> l = this.renglones();
			for (int i = 0; i < l.size(); i++) {
				Renglon r = l.get(i);
				ItemStack icono = icono(r.icono, (r.aviso ? "&a&l" : "&e") + r.nombre, (r.van >= r.todos ? "&a" : "&f") + r.cuenta + " &8· " + (r.aviso ? "&a" : "&f") + r.detalle, "&7" + r.ayuda);
				this.boton(this.dibujado ? 9 + 9 * i : 20 + i, this.dibujado ? 9 : 1, 1, icono, r.accion);
				if (this.dibujado && this.vista == Vista.ENCARGOS) {
					this.getContainer().setItem(9 + 9 * i, icono);
				}
			}
			return;
		}
		if (this.dibujado) {
			this.boton(8, 1, 1, icono(Items.ARROW, "&fVolver"), x -> this.ver(Vista.PROGRESOS, null));
		}
		List<AdvancementHolder> l = this.ordenados();
		int caben = this.caben();
		for (int i = 0; i < caben && this.hoja * caben + i < l.size(); i++) {
			this.getContainer().setItem(9 + i, this.objeto(l.get(this.hoja * caben + i)));
		}
		this.boton(45, 3, 1, icono(Items.ARROW, "&fVolver"), x -> this.ver(Vista.PROGRESOS, null));
		if (this.hojas() > 1) {
			this.boton(48, 6, 1, icono(Items.MAP, "&f&l" + this.abajo()), x -> {
				this.hoja = (this.hoja + 1) % this.hojas();
				this.refrescar();
			});
		}
	}

	@Override
	protected void decir(String frase) {
		if (!frase.isEmpty()) {
			this.jugador.sendSystemMessage(Texto.aviso("&f" + frase));
		}
	}
}
